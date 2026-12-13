package com.skd.dictionary.fragment

import android.graphics.Rect
import android.media.AudioManager
import android.os.Bundle
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.RelativeSizeSpan
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LanguageSpinnerAdapter
import com.skd.dictionary.adapter.ReadTitleAdapter
import com.skd.dictionary.utils.AgeGroup
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadAloudPlayer
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.SpokenPart
import com.skd.dictionary.utils.VolumeLevel
import com.skd.dictionary.view.StoryStageView

/**
 * "Read" tab. The reader picks a language and an age group, then stories, poems, play or quiz.
 * Stories and poems open over the list, with a little stage where the characters come on as the
 * story is told, and a button that reads them aloud (with music, or voice only) and lights up the
 * sentence or line being read. Quiz and Play open a picture quiz and a balloon game for Nursery,
 * LKG and UKG. Only English has titles so far.
 */
class ReadFragment : Fragment(R.layout.fragment_read) {

    private var ageIndex = 0
    private var section = SECTION_POEM
    /** The story or poem being read, or null while the list shows. */
    private var openTitle: String? = null
    private var onScreen = false

    private val sectionButtons = listOf(
        R.id.btnSectionPoem, R.id.btnSectionStory, R.id.btnSectionPlay, R.id.btnSectionQuiz
    )

    private val group: AgeGroup
        get() = ReadingCatalogue.groups[ageIndex]

    private var list: RecyclerView? = null
    private var soon: View? = null
    private var reader: View? = null
    private lateinit var titleAdapter: ReadTitleAdapter
    private var player: ReadAloudPlayer? = null
    /** Marks the sentence or line being read in the open text. */
    private var highlight: BackgroundColorSpan? = null
    private var stage: StoryStageView? = null
    private var wordVoice: ClipPlayer? = null
    private var gameCard: View? = null
    private var clips: ClipPlayer? = null
    private var quiz: QuizScreen? = null
    private var play: PlayScreen? = null
    private lateinit var settings: AppSettings

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            ageIndex = it.getInt(KEY_AGE).coerceIn(ReadingCatalogue.groups.indices)
            section = it.getInt(KEY_SECTION)
            openTitle = it.getString(KEY_TITLE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_AGE, ageIndex)
        outState.putInt(KEY_SECTION, section)
        outState.putString(KEY_TITLE, openTitle)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = AppSettings(requireContext())
        soon = view.findViewById(R.id.tvReadSoon)
        reader = view.findViewById(R.id.readReader)
        stage = view.findViewById<StoryStageView>(R.id.readStage).also { it.onSay = { name -> say(name) } }
        gameCard = view.findViewById(R.id.readGameCard)
        setUpGames(view)
        titleAdapter = ReadTitleAdapter { open(it) }
        list = view.findViewById<RecyclerView>(R.id.rvReadTitles).apply {
            layoutManager = GridLayoutManager(context, resources.getInteger(R.integer.read_columns))
            adapter = titleAdapter
        }
        setUpLanguages(view.findViewById(R.id.spinnerRead))
        setUpAges(view)
        view.findViewById<RadioGroup>(R.id.sectionGroup).apply {
            check(sectionButtons[section])
            setOnCheckedChangeListener { _, checkedId ->
                section = sectionButtons.indexOf(checkedId)
                showSection()
            }
        }
        view.findViewById<View>(R.id.btnReadBack).setOnClickListener { close() }
        setUpReadAloud(view)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)

        showSection()
        openTitle?.let { open(it) }
    }

    /** Every language the Learn tab has is listed; the ones with nothing to read are dimmed. */
    private fun setUpLanguages(spinner: Spinner) {
        val items = Alphabets.all.map {
            LanguageSpinnerAdapter.LanguageItem(it.name, "", it.nativeName, enabled = it.name == READY_LANGUAGE)
        }
        spinner.adapter = LanguageSpinnerAdapter(requireContext(), items)
        spinner.setSelection(items.indexOfFirst { it.enabled }, false)
    }

    private fun setUpAges(view: View) {
        val ages = view.findViewById<RadioGroup>(R.id.ageGroups)
        val inRow = ages.orientation == RadioGroup.HORIZONTAL
        val gap = (6 * resources.displayMetrics.density).toInt()
        // Every chip gets the width of the widest name, so no name wraps and they line up.
        val chipWidth = chipWidth()
        ReadingCatalogue.groups.forEachIndexed { index, age ->
            val chip = layoutInflater.inflate(R.layout.item_age_group, ages, false) as RadioButton
            chip.id = View.generateViewId()
            chip.isSaveEnabled = false
            // The name, with the ages in smaller type under it
            val label = "${age.name}\n${getString(R.string.read_ages, age.ages)}"
            chip.text = SpannableString(label).apply {
                setSpan(RelativeSizeSpan(0.75f), age.name.length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            chip.layoutParams = (chip.layoutParams as ViewGroup.MarginLayoutParams).apply {
                if (inRow) {
                    width = chipWidth
                    marginEnd = gap
                } else {
                    width = ViewGroup.LayoutParams.MATCH_PARENT
                    bottomMargin = gap
                }
            }
            ages.addView(chip)
            if (index == ageIndex) {
                ages.check(chip.id)
                // Bring the chosen group into view, after a rotation too.
                chip.post { chip.requestRectangleOnScreen(Rect(0, 0, chip.width, chip.height), true) }
            }
            chip.setOnClickListener {
                ageIndex = index
                showSection()
            }
        }
    }

    /** The width that fits the longest group name and its ages line on one line each. */
    private fun chipWidth(): Int {
        val probe = layoutInflater.inflate(R.layout.item_age_group, null, false) as RadioButton
        val paint = probe.paint
        val widest = ReadingCatalogue.groups.maxOf { age ->
            maxOf(
                paint.measureText(age.name),
                paint.measureText(getString(R.string.read_ages, age.ages)) * 0.75f,
            )
        }
        return (widest + probe.paddingLeft + probe.paddingRight + 4 * resources.displayMetrics.density).toInt()
            .coerceAtLeast(probe.minWidth)
    }

    /**
     * Lists the titles of the chosen age group and section. Quiz and Play show the card that
     * starts the game, for the age groups that have one.
     */
    private fun showSection() {
        val titles = when (section) {
            SECTION_POEM -> group.poems
            SECTION_STORY -> group.stories
            else -> emptyList()
        }
        val ready = readyFiles()
        titleAdapter.submit(titles.map { ReadTitleAdapter.Item(it, fileName(it) in ready) })
        list?.scrollToPosition(0)
        list?.isVisible = titles.isNotEmpty()
        val game = if (section == SECTION_QUIZ || section == SECTION_PLAY) gameFile() else null
        soon?.isVisible = titles.isEmpty() && game == null
        gameCard?.isVisible = game != null
        if (game != null) showGameCard()
    }

    /** The quiz or play file of this age group, when it has one. */
    private fun gameFile(): String? {
        val kind = if (section == SECTION_QUIZ) "quiz" else "play"
        val file = ReadGames.level(group) + ".txt"
        val files = requireContext().assets.list("read/en/$kind").orEmpty()
        return if (file in files) "read/en/$kind/$file" else null
    }

    private fun showGameCard() {
        val view = view ?: return
        val isQuiz = section == SECTION_QUIZ
        view.findViewById<TextView>(R.id.tvGameIcon).text = if (isQuiz) "🧩" else "🔤"
        view.findViewById<TextView>(R.id.tvGameTitle)
            .setText(if (isQuiz) R.string.game_quiz_title else R.string.game_play_title)
        view.findViewById<TextView>(R.id.tvGameAbout).setText(
            when {
                isQuiz -> R.string.game_quiz_about
                ReadGames.level(group) == "lkg" -> R.string.game_play_about_lkg
                ReadGames.level(group) == "ukg" -> R.string.game_play_about_ukg
                else -> R.string.game_play_about_nursery
            }
        )
        val icon = view.findViewById<View>(R.id.tvGameIcon)
        icon.animate().cancel()
        icon.rotation = -8f
        icon.animate().rotation(8f).setDuration(700).withEndAction {
            icon.animate().rotation(0f).setDuration(400).start()
        }.start()
    }

    private fun setUpGames(view: View) {
        val clips = ClipPlayer(requireContext()).also { this.clips = it }
        val cheers = readCheers()
        quiz = QuizScreen(view.findViewById(R.id.readQuiz), clips, cheers) { closeGame() }
        play = PlayScreen(view.findViewById(R.id.readPlay), clips, cheers) { closeGame() }
        view.findViewById<View>(R.id.btnGameStart).setOnClickListener { startGame() }
    }

    /** What is said for a right answer, a wrong one, and at the end. */
    private fun readCheers(): Map<String, List<String>> = try {
        ReadGames.parseCheers(requireContext().assets.open("read/en/cheers.txt").bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        emptyMap()
    }

    private fun startGame() {
        val file = gameFile() ?: return
        val text = requireContext().assets.open(file).bufferedReader().use { it.readText() }
        warnIfQuiet()
        if (section == SECTION_QUIZ) quiz?.start(ReadGames.parseQuiz(text).shuffled().take(GAME_ROUNDS))
        else play?.start(ReadGames.parsePlay(text).take(GAME_ROUNDS))
        updateBack()
    }

    private fun closeGame() {
        quiz?.close()
        play?.close()
        updateBack()
    }

    private fun folder() = "read/en/" + folderName()

    private fun fileName(title: String) = ReadingCatalogue.slug(title) + ".txt"

    /** The files of this section that have been added to the assets. */
    private fun readyFiles(): Set<String> =
        requireContext().assets.list(folder()).orEmpty().toSet()

    private fun open(title: String) {
        val view = view ?: return
        if (fileName(title) !in readyFiles()) return
        openTitle = title
        view.findViewById<TextView>(R.id.tvReadTitle).text = title
        val words = requireContext().assets
            .open("${folder()}/${fileName(title)}")
            .bufferedReader()
            .use { it.readText().trim() }
        // Spannable, so the part being read can be lit up, and every word says itself when tapped
        view.findViewById<TextView>(R.id.tvReadText).apply {
            setText(tappableWords(words), TextView.BufferType.SPANNABLE)
            movementMethod = LinkMovementMethod.getInstance()
            highlightColor = android.graphics.Color.TRANSPARENT
        }
        highlight = null
        view.findViewById<ScrollView>(R.id.readScroll).scrollTo(0, 0)
        reader?.isVisible = true
        stage?.setStory(title, words, folderName(), ReadingCatalogue.slug(title))
        loadReading()
        showMusic()
        view.findViewById<View>(R.id.btnReadNext).visibility =
            if (nextTitle() != null) View.VISIBLE else View.INVISIBLE
        updateBack()
    }

    /** [words] with each word a tap that says it aloud, so a child can hear any word again. */
    private fun tappableWords(words: String): SpannableString {
        val text = SpannableString(words)
        for (match in WORD.findAll(words)) {
            text.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) = sayWord(text, match.range.first, match.range.last + 1)
                override fun updateDrawState(ds: TextPaint) {
                    ds.isUnderlineText = false
                }
            }, match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    /** Says the word from [from] to [to] of [text], lighting it up while it is said. */
    private fun sayWord(text: Spannable, from: Int, to: Int) {
        val context = context ?: return
        say(text.substring(from, to))
        val glow = BackgroundColorSpan(ContextCompat.getColor(context, R.color.read_word_tap))
        text.setSpan(glow, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        textView()?.postDelayed({ text.removeSpan(glow) }, WORD_GLOW_MS)
    }

    /** Says [word] aloud, pausing the reading so the two voices don't talk over each other. */
    private fun say(word: String) {
        if (player?.isPlaying == true) player?.pause()
        val voice = wordVoice ?: ClipPlayer(requireContext()).also { wordVoice = it }
        voice.say(word.trim('\'', '’'))
    }

    /** Gets the open text ready to read, with music or voice only as the child chose. */
    private fun loadReading() {
        val title = openTitle ?: return
        player?.load(folderName(), ReadingCatalogue.slug(title), title, textView()?.text.toString(), settings.readMusic)
    }

    /** Shows the two ways to listen, Music or Plain voice, with the chosen one lit. */
    private fun showMusic() {
        val view = view ?: return
        val modes = view.findViewById<RadioGroup>(R.id.readMode)
        val title = openTitle
        modes.isVisible = title != null && player?.hasMusic(folderName(), ReadingCatalogue.slug(title)) == true
        view.findViewById<RadioButton>(R.id.btnModeMusic).setText(
            if (section == SECTION_POEM) R.string.read_mode_music_poem else R.string.read_mode_music
        )
        modes.check(if (settings.readMusic) R.id.btnModeMusic else R.id.btnModePlain)
    }

    /** Switches between the version with music and the voice alone, from the start. */
    private fun setMusic(on: Boolean) {
        if (settings.readMusic == on) return
        val wasPlaying = player?.isPlaying == true
        settings.readMusic = on
        loadReading()
        showMusic()
        showPlaying(false)
        if (wasPlaying) player?.play()
    }

    private fun close() {
        if (quiz?.isOpen == true || play?.isOpen == true) return closeGame()
        player?.stop()
        openTitle = null
        reader?.isVisible = false
        updateBack()
    }

    /** Called by the screen as tabs change, so Back only closes a story that can be seen. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        if (!visible) {
            player?.pause()
            clips?.stopSpeaking()
            play?.pause()
        }
        updateBack()
    }

    private fun folderName() = if (section == SECTION_POEM) "poem" else "story"

    private fun textView(): TextView? = view?.findViewById(R.id.tvReadText)

    /** The next story or poem of the list that can be read, after the open one. */
    private fun nextTitle(): String? {
        val titles = if (section == SECTION_POEM) group.poems else group.stories
        val ready = readyFiles()
        return titles.drop(titles.indexOf(openTitle) + 1).firstOrNull { fileName(it) in ready }
    }

    private fun setUpReadAloud(view: View) {
        player = ReadAloudPlayer(requireContext(), object : ReadAloudPlayer.Listener {
            override fun onPart(part: SpokenPart?) = showPart(part)
            override fun onPlayingChanged(playing: Boolean) = showPlaying(playing)
            override fun onFinished() = showPlaying(false)
        })
        view.findViewById<View>(R.id.btnReadPlay).setOnClickListener {
            if (player?.isPlaying != true) warnIfQuiet()
            player?.toggle()
        }
        view.findViewById<View>(R.id.btnReadRestart).setOnClickListener {
            warnIfQuiet()
            player?.restart()
        }
        view.findViewById<View>(R.id.btnModeMusic).setOnClickListener { setMusic(true) }
        view.findViewById<View>(R.id.btnModePlain).setOnClickListener { setMusic(false) }
        view.findViewById<View>(R.id.btnReadNext).setOnClickListener {
            val next = nextTitle() ?: return@setOnClickListener
            open(next)
            player?.play()
        }
    }

    private fun showPlaying(playing: Boolean) {
        val view = view ?: return
        stage?.setPlaying(playing, withNotes = section == SECTION_POEM || settings.readMusic)
        view.findViewById<ImageView>(R.id.ivReadPlay)
            .setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        view.findViewById<TextView>(R.id.tvReadPlay)
            .setText(if (playing) R.string.read_pause else R.string.read_to_me)
    }

    /** Lights up the part being read, and scrolls so the child can follow it. */
    private fun showPart(part: SpokenPart?) {
        val text = textView() ?: return
        val spannable = text.text as? Spannable ?: return
        highlight?.let { spannable.removeSpan(it) }
        highlight = null
        if (part == null || part.isTitle || part.to > spannable.length) return
        val parts = player?.spokenParts.orEmpty().filter { !it.isTitle }
        stage?.showPart(spannable.substring(part.from, part.to), parts.indexOf(part).coerceAtLeast(0), parts.size)
        highlight = BackgroundColorSpan(ContextCompat.getColor(requireContext(), R.color.read_highlight)).also {
            spannable.setSpan(it, part.from, part.to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val layout = text.layout ?: return
        val scroll = view?.findViewById<ScrollView>(R.id.readScroll) ?: return
        val top = text.top + text.paddingTop + layout.getLineTop(layout.getLineForOffset(part.from))
        val bottom = text.top + text.paddingTop + layout.getLineBottom(layout.getLineForOffset(part.to - 1))
        if (top < scroll.scrollY || bottom > scroll.scrollY + scroll.height) {
            scroll.smoothScrollTo(0, (top - scroll.height / 4).coerceAtLeast(0))
        }
    }

    /** A child can't hear the story on a muted or very quiet phone, so say so once per story. */
    private fun warnIfQuiet() {
        val audio = context?.getSystemService(AudioManager::class.java) ?: return
        val level = VolumeLevel(
            audio.getStreamVolume(AudioManager.STREAM_MUSIC),
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        )
        if (level.isLow) Toast.makeText(requireContext(), R.string.read_volume_low, Toast.LENGTH_LONG).show()
    }

    override fun onPause() {
        super.onPause()
        player?.pause()
        clips?.stopSpeaking()
        play?.pause()
    }

    private fun updateBack() {
        back.isEnabled = onScreen && (openTitle != null || quiz?.isOpen == true || play?.isOpen == true)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        player?.release()
        player = null
        clips?.release()
        clips = null
        wordVoice?.release()
        wordVoice = null
        quiz = null
        play = null
        stage = null
        gameCard = null
        highlight = null
        list = null
        soon = null
        reader = null
    }

    private companion object {
        const val SECTION_POEM = 0
        const val SECTION_STORY = 1
        const val SECTION_PLAY = 2
        const val SECTION_QUIZ = 3
        const val GAME_ROUNDS = 10
        const val READY_LANGUAGE = "English"
        const val KEY_AGE = "read_age"
        const val KEY_SECTION = "read_section"
        const val KEY_TITLE = "read_title"
        const val WORD_GLOW_MS = 900L
        val WORD = Regex("[A-Za-z][A-Za-z'’-]*")
    }
}
