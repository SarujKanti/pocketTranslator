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
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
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
import androidx.appcompat.app.AlertDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.adapter.LanguageSpinnerAdapter
import com.skd.dictionary.adapter.ReadTitleAdapter
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.AgeGroup
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadAloudPlayer
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.SpokenPart
import com.skd.dictionary.utils.StoryBookPlan
import com.skd.dictionary.utils.StoryBooks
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
    /** The whole text of the open story or poem. */
    private var openWords = ""
    /** The line being sung, and the marks on the word being sung in it. */
    private var sungPart: SpokenPart? = null
    private var nowSung: List<Any> = emptyList()
    private var nowSungAt = -1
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
    private var create: CreateStoryScreen? = null
    /** A story open as a picture book, page by page. */
    private var book: StoryBook? = null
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
        titleAdapter = ReadTitleAdapter { openOrUnlock(it) }
        Coins.get(requireContext()).addListener(refreshLocks)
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
        book = StoryBook(view.findViewById(R.id.readReader), stage!!, clips!!, { player }, ::tappableWords)
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)

        showSection()
        // A title kept open across a turn of the phone stays shut if it was locked since.
        openTitle?.let { title ->
            val titles = if (section == SECTION_POEM) group.poems else group.stories
            if (isLocked(titles.indexOf(title), title)) openTitle = null else open(title)
        }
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
            chip.tag = index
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
        if (inRow) fitChips(view, ages, chipWidth, gap)
    }

    /**
     * Sizes the chips so a whole number of them fills the row exactly, and makes the row settle on
     * a chip's edge after a scroll, so no chip is ever left half cut at the side.
     */
    private fun fitChips(view: View, ages: RadioGroup, least: Int, gap: Int) {
        val scroll = view.findViewById<android.widget.HorizontalScrollView>(R.id.ageScroll) ?: return
        scroll.post {
            val room = scroll.width - scroll.paddingLeft - scroll.paddingRight
            if (room <= 0) return@post
            val fit = ((room + gap) / (least + gap)).coerceIn(1, ages.childCount)
            val width = (room - gap * (fit - 1)) / fit
            for (i in 0 until ages.childCount) {
                val chip = ages.getChildAt(i)
                chip.layoutParams = (chip.layoutParams as ViewGroup.MarginLayoutParams).apply {
                    this.width = width
                    marginEnd = if (i == ages.childCount - 1) 0 else gap
                }
            }
            val step = width + gap
            val settle = Runnable {
                val to = ((scroll.scrollX + step / 2) / step) * step
                if (to != scroll.scrollX) scroll.smoothScrollTo(to, 0)
            }
            scroll.setOnScrollChangeListener { _, _, _, _, _ ->
                scroll.removeCallbacks(settle)
                scroll.postDelayed(settle, 160)
            }
            // Start on the chosen group's page of chips
            val page = (ageIndex / fit) * fit
            scroll.scrollTo(minOf(page * step, (ages.childCount - fit) * step), 0)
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
        submitTitles(titles)
        list?.scrollToPosition(0)
        list?.isVisible = titles.isNotEmpty()
        val game = if (section == SECTION_QUIZ || section == SECTION_PLAY) gameFile() else null
        soon?.isVisible = titles.isEmpty() && game == null
        gameCard?.isVisible = game != null
        view?.findViewById<View>(R.id.readCreateCard)?.isVisible = section == SECTION_STORY
        if (game != null) showGameCard()
    }

    private fun submitTitles(titles: List<String>) {
        val ready = readyFiles()
        titleAdapter.submit(titles.mapIndexed { i, title ->
            ReadTitleAdapter.Item(title, fileName(title) in ready, if (isLocked(i, title)) cost() else 0)
        })
    }

    /** Locks and prices change when coins are spent, here or on another phone. */
    private val refreshLocks: (Int) -> Unit = {
        list?.post {
            if (view != null && (section == SECTION_STORY || section == SECTION_POEM)) {
                submitTitles(if (section == SECTION_POEM) group.poems else group.stories)
            }
        }
    }

    /**
     * True when [title], at [position] of its list, must be opened with coins first. Only the
     * Nursery, LKG and UKG lists have extra titles past the 10 free ones.
     */
    private fun isLocked(position: Int, title: String): Boolean =
        Coins.LOCKS_ON && ageIndex < COIN_LEVELS && (section == SECTION_STORY || section == SECTION_POEM) &&
            Coins.get(requireContext()).isLocked(position, ReadingCatalogue.slug(title))

    private fun cost() = if (section == SECTION_POEM) Coins.POEM_COST else Coins.STORY_COST

    /** Opens a free title, or asks to spend coins on a locked one. */
    private fun openOrUnlock(title: String) {
        val titles = if (section == SECTION_POEM) group.poems else group.stories
        if (!isLocked(titles.indexOf(title), title)) {
            open(title)
            return
        }
        val context = requireContext()
        // Spending coins needs a login, like the coin button, once Gmail sign-in is set up.
        if (com.skd.dictionary.utils.Account.isSetUp(context) &&
            !com.skd.dictionary.utils.Account.isSignedIn(context)
        ) {
            AlertDialog.Builder(context)
                .setTitle(R.string.unlock_login_title)
                .setMessage(R.string.unlock_login_message)
                .setPositiveButton(R.string.coins_login) { _, _ ->
                    startActivity(
                        android.content.Intent(context, com.skd.dictionary.activity.LoginActivity::class.java)
                            .putExtra(com.skd.dictionary.activity.LoginActivity.EXTRA_REQUIRED, true)
                    )
                }
                .setNegativeButton(R.string.coins_not_now, null)
                .show().also { unlockDialog = it }
            return
        }
        val coins = Coins.get(context)
        val cost = cost()
        if (coins.balance < cost) {
            AlertDialog.Builder(context)
                .setTitle(getString(R.string.unlock_title, title))
                .setMessage(resources.getQuantityString(R.plurals.unlock_short, cost, cost))
                .setPositiveButton(R.string.coins_ok, null)
                .show().also { unlockDialog = it }
            return
        }
        AlertDialog.Builder(context)
            .setTitle(getString(R.string.unlock_title, title))
            .setMessage(resources.getQuantityString(R.plurals.unlock_message, cost, cost, coins.balance))
            .setPositiveButton(R.string.unlock_yes) { _, _ ->
                if (coins.unlock(ReadingCatalogue.slug(title), cost) && view != null) {
                    showSection()
                    open(title)
                }
            }
            .setNegativeButton(R.string.unlock_not_now, null)
            .show().also { unlockDialog = it }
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
        create = CreateStoryScreen(view.findViewById(R.id.readCreate), clips) { closeGame() }
        view.findViewById<View>(R.id.btnGameStart).setOnClickListener { startGame() }
        view.findViewById<View>(R.id.readCreateCard).setOnClickListener {
            player?.pause()
            create?.open(ReadGames.level(group))
            updateBack()
        }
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
        else play?.open(ReadGames.level(group), ReadGames.parsePlay(text))
        updateBack()
    }

    private fun closeGame() {
        quiz?.close()
        play?.close()
        create?.close()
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
        openWords = words
        // Spannable, so the part being read can be lit up, and every word says itself when tapped
        view.findViewById<TextView>(R.id.tvReadText).apply {
            setText(if (section == SECTION_POEM) singAlong(words) else tappableWords(words), TextView.BufferType.SPANNABLE)
            movementMethod = LinkMovementMethod.getInstance()
            highlightColor = android.graphics.Color.TRANSPARENT
        }
        highlight = null
        view.findViewById<ScrollView>(R.id.readScroll).scrollTo(0, 0)
        reader?.isVisible = true
        stage?.setStory(title, words, folderName(), ReadingCatalogue.slug(title))
        nowSung = emptyList()
        sungPart = null
        if (section == SECTION_POEM) {
            stage?.setWeather(weatherFor(words))
            stage?.showClap(true) {
                clips?.sound(ClipPlayer.CLAP)
            }
        }
        loadReading()
        showMusic()
        // A story with a book plan opens as a picture book, page by page
        val plan = if (section == SECTION_STORY) bookPlan(ReadingCatalogue.slug(title)) else null
        if (plan != null && plan.pages.isNotEmpty()) book?.open(ReadingCatalogue.slug(title), words, plan) else book?.close()
        view.findViewById<View>(R.id.btnReadNext).visibility =
            if (nextTitle() != null) View.VISIBLE else View.INVISIBLE
        updateBack()
    }

    /** How story [name] is laid out as a picture book, when it has a plan. */
    private fun bookPlan(name: String): StoryBookPlan? = try {
        StoryBooks.parse(requireContext().assets.open("read/en/book/$name.txt").bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        null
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

    /**
     * A poem to sing along with: tapping a line sings that line again, and the lines that come
     * back (the chorus) are in their own colour.
     */
    private fun singAlong(words: String): SpannableString {
        val text = SpannableString(words)
        val lines = mutableListOf<IntRange>()
        var start = 0
        for (i in 0..words.length) {
            if (i == words.length || words[i] == '\n') {
                if (words.substring(start, i).isNotBlank()) lines += start until i
                start = i + 1
            }
        }
        val counts = lines.groupingBy { words.substring(it.first, it.last + 1).trim().lowercase() }.eachCount()
        val hook = ContextCompat.getColor(requireContext(), R.color.read_hook)
        for (line in lines) {
            val from = line.first + words.substring(line.first, line.last + 1).indexOfFirst { !it.isWhitespace() }
            val to = line.last + 1
            text.setSpan(object : ClickableSpan() {
                override fun onClick(widget: View) = singLine(from)
                override fun updateDrawState(ds: TextPaint) {
                    ds.isUnderlineText = false
                }
            }, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if ((counts[words.substring(line.first, line.last + 1).trim().lowercase()] ?: 0) > 1) {
                text.setSpan(ForegroundColorSpan(hook), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return text
    }

    /** Sings the line of the open poem that starts at [offset], then stops. */
    private fun singLine(offset: Int) {
        val parts = player?.spokenParts.orEmpty()
        val index = parts.indexOfFirst { !it.isTitle && offset >= it.from && offset < it.to }
            .takeIf { it >= 0 } ?: parts.indexOfFirst { !it.isTitle && it.from >= offset }
        if (index < 0) return
        warnIfQuiet()
        clips?.stopSpeaking()
        player?.playPart(index)
    }

    /** What falls over a poem's picture: rain, snow, stars or leaves, from what it is about. */
    private fun weatherFor(words: String): String? {
        val w = words.lowercase()
        fun has(vararg keys: String) = keys.any { Regex("\\b$it").containsMatchIn(w) }
        return when {
            has("rain", "shower", "drizzl") -> "💧"
            has("snow", "winter", "frost") -> "❄️"
            has("star", "twinkl", "moon", "night", "sleep", "bed") -> "✨"
            has("tree", "leaf", "leaves", "garden", "flower", "bush") -> "🍃"
            has("sea", "sail", "fish", "boat", "swim") -> "💦"
            else -> "✨"
        }
    }

    /** Lights up the word being sung in the line being sung: it grows and turns bright. */
    private fun showSungWord(positionMs: Int) {
        if (section != SECTION_POEM) return
        val part = sungPart ?: return
        val spannable = textView()?.text as? Spannable ?: return
        if (part.to > spannable.length || part.endMs <= part.startMs) return
        val line = spannable.substring(part.from, part.to)
        val words = WORD.findAll(line).toList()
        if (words.isEmpty()) return
        val fraction = ((positionMs - part.startMs).toFloat() / (part.endMs - part.startMs)).coerceIn(0f, 0.999f)
        val weights = words.map { it.value.length + 2 }
        var reach = fraction * weights.sum()
        var index = 0
        while (index < words.lastIndex && reach >= weights[index]) {
            reach -= weights[index]
            index++
        }
        val from = part.from + words[index].range.first
        val to = part.from + words[index].range.last + 1
        if (nowSungAt == from) return
        nowSung.forEach { spannable.removeSpan(it) }
        nowSungAt = from
        val bright = ContextCompat.getColor(requireContext(), R.color.read_now)
        nowSung = listOf(ForegroundColorSpan(bright), UnderlineSpan(), RelativeSizeSpan(1.12f))
        nowSung.forEach { spannable.setSpan(it, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }

    private fun clearSungWord() {
        val spannable = textView()?.text as? Spannable
        nowSung.forEach { spannable?.removeSpan(it) }
        nowSung = emptyList()
        nowSungAt = -1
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
        player?.load(folderName(), ReadingCatalogue.slug(title), title, openWords, settings.readMusic && section == SECTION_POEM)
    }

    /** Shows the two ways to listen, Music or Plain voice, with the chosen one lit. */
    private fun showMusic() {
        val view = view ?: return
        val modes = view.findViewById<RadioGroup>(R.id.readMode)
        val title = openTitle
        modes.isVisible = title != null && section == SECTION_POEM && player?.hasMusic(folderName(), ReadingCatalogue.slug(title)) == true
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
        if (play?.backToMenu() == true) return
        if (quiz?.isOpen == true || play?.isOpen == true || create?.isOpen == true) return closeGame()
        player?.stop()
        book?.close()
        stage?.setWeather(null)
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
            create?.stopTelling()
            book?.pauseSound()
        } else {
            book?.resumeSound()
        }
        updateBack()
    }

    private fun folderName() = if (section == SECTION_POEM) "poem" else "story"

    private fun textView(): TextView? = view?.findViewById(R.id.tvReadText)

    /** The next story or poem of the list that can be read, after the open one. */
    private fun nextTitle(): String? {
        val titles = if (section == SECTION_POEM) group.poems else group.stories
        val ready = readyFiles()
        val from = titles.indexOf(openTitle) + 1
        return titles.withIndex().drop(from)
            .firstOrNull { (i, title) -> fileName(title) in ready && !isLocked(i, title) }?.value
    }

    private fun setUpReadAloud(view: View) {
        player = ReadAloudPlayer(requireContext(), object : ReadAloudPlayer.Listener {
            override fun onPart(part: SpokenPart?) = showPart(part)
            override fun onPlayingChanged(playing: Boolean) = showPlaying(playing)
            override fun onFinished() {
                showPlaying(false)
                clearSungWord()
                book?.onFinished()
            }

            override fun onTick(positionMs: Int) = showSungWord(positionMs)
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
        stage?.setPlaying(playing, withNotes = section == SECTION_POEM)
        book?.underVoice(playing)
        view.findViewById<ImageView>(R.id.ivReadPlay)
            .setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        view.findViewById<TextView>(R.id.tvReadPlay)
            .setText(if (playing) R.string.read_pause else R.string.read_to_me)
    }

    /** Lights up the part being read, and scrolls so the child can follow it. */
    private fun showPart(part: SpokenPart?) {
        book?.takeIf { it.isOpen }?.let { pages ->
            if (part != null && !part.isTitle && part.to <= openWords.length) {
                val parts = player?.spokenParts.orEmpty().filter { !it.isTitle }
                stage?.showPart(openWords.substring(part.from, part.to), parts.indexOf(part).coerceAtLeast(0), parts.size)
            }
            pages.onPart(part)
            return
        }
        val text = textView() ?: return
        val spannable = text.text as? Spannable ?: return
        if (part != sungPart) clearSungWord()
        sungPart = part?.takeIf { !it.isTitle }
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
        create?.stopTelling()
        book?.pauseSound()
    }

    override fun onResume() {
        super.onResume()
        if (onScreen) book?.resumeSound()
    }

    private fun updateBack() {
        back.isEnabled = onScreen && (openTitle != null || quiz?.isOpen == true || play?.isOpen == true || create?.isOpen == true)
    }

    /** The unlock question, closed with the screen so it can't leak when the phone is turned. */
    private var unlockDialog: AlertDialog? = null

    override fun onDestroyView() {
        super.onDestroyView()
        unlockDialog?.dismiss()
        unlockDialog = null
        Coins.get(requireContext()).removeListener(refreshLocks)
        player?.release()
        player = null
        clips?.release()
        clips = null
        wordVoice?.release()
        wordVoice = null
        book?.release()
        book = null
        quiz = null
        play = null
        create?.release()
        create = null
        stage = null
        gameCard = null
        highlight = null
        list = null
        soon = null
        reader = null
    }

    private companion object {
        /** Nursery, LKG and UKG: the levels with extra titles to open with coins. */
        const val COIN_LEVELS = 3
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
