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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.play.core.assetpacks.AssetPackState
import com.google.android.play.core.assetpacks.model.AssetPackStatus
import com.skd.dictionary.R
import com.skd.dictionary.adapter.ReadTitleAdapter
import com.skd.dictionary.utils.Coins
import com.skd.dictionary.utils.AgeGroup
import com.skd.dictionary.utils.ColourPlan
import com.skd.dictionary.utils.ColourTask
import com.skd.dictionary.utils.DrawingSpec
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ContentPacks
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.QuestionDiary
import com.skd.dictionary.utils.QuestionFile
import com.skd.dictionary.utils.KidRecord
import com.skd.dictionary.utils.ReadAloudPlayer
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.ReadLanguage
import com.skd.dictionary.utils.SpokenPart
import com.skd.dictionary.utils.StoryBookPlan
import com.skd.dictionary.utils.StoryBooks
import com.skd.dictionary.utils.VolumeLevel
import com.skd.dictionary.view.StoryStageView

/**
 * "Read" tab. The reader picks a language and an age group, then stories, poems, play or quiz.
 * A story opens over the list, with a little stage where the characters come on as it is told, and
 * a button that reads it aloud and lights up the sentence being read. A poem opens on a screen of
 * its own, run by [PoemReader]. Quiz and Play open a picture quiz and a balloon game for Nursery,
 * LKG and UKG. Only English has titles so far.
 */
class ReadFragment : Fragment(R.layout.fragment_read) {

    private var ageIndex = 0
    private var section = SECTION_POEM
    /** The story or poem being read, or null while the list shows. */
    private var openTitle: String? = null
    private var openPage = -1
    /** The whole text of the open story or poem. */
    private var openWords = ""
    private var onScreen = false

    private val sectionButtons = listOf(
        R.id.btnSectionPoem, R.id.btnSectionStory, R.id.btnSectionPlay, R.id.btnSectionQuiz, R.id.btnSectionColour
    )

    private val group: AgeGroup
        get() = levels()[ageIndex.coerceIn(levels().indices)]

    private var list: RecyclerView? = null
    /** The Colouring section's pictures. */
    private var colourGrid: RecyclerView? = null
    private val colourPictures = ColourPictures { colourIn(it) }
    private var soon: View? = null
    private var reader: View? = null
    private lateinit var titleAdapter: ReadTitleAdapter
    private var player: ReadAloudPlayer? = null
    /** The screen of an opened poem. */
    private var poem: PoemReader? = null
    /** Marks the sentence or line being read in the open text. */
    private var highlight: BackgroundColorSpan? = null
    private var stage: StoryStageView? = null
    private var wordVoice: ClipPlayer? = null
    private var gameCard: View? = null
    private var clips: ClipPlayer? = null
    private var quiz: QuizScreen? = null
    private var play: PlayScreen? = null
    private var create: CreateStoryScreen? = null
    /** The colour game of a story or rhyme, laid over it. */
    private var colour: ColourStudio? = null
    /** A story open as a picture book, page by page. */
    private var book: StoryBook? = null
    private lateinit var settings: AppSettings

    /** The question before a class's stories download, while it shows. */
    private var packDialog: AlertDialog? = null
    /** The pack being downloaded for the title tapped, the title, its section and its class's name. */
    private var waitingPack: String? = null
    private var waitingTitle: String? = null
    private var waitingSection = -1
    private var waitingClass = ""

    private val packListener: (AssetPackState) -> Unit = listener@{ state ->
        if (state.name() != waitingPack) return@listener
        val context = context ?: return@listener
        when (state.status()) {
            AssetPackStatus.COMPLETED -> {
                waitingPack = null
                Toast.makeText(context, getString(R.string.pack_ready, waitingClass), Toast.LENGTH_SHORT).show()
                // Open what was tapped, if the child is still on that list
                val title = waitingTitle
                if (view != null && title != null && openTitle == null && section == waitingSection) open(title)
            }
            AssetPackStatus.FAILED, AssetPackStatus.CANCELED -> {
                waitingPack = null
                Toast.makeText(context, R.string.pack_failed, Toast.LENGTH_LONG).show()
            }
            AssetPackStatus.WAITING_FOR_WIFI, AssetPackStatus.REQUIRES_USER_CONFIRMATION ->
                activity?.let { ContentPacks.askIfNeeded(it, state) }
        }
    }

    private val back = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = close()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedInstanceState?.let {
            ageIndex = it.getInt(KEY_AGE).coerceAtLeast(0)
            section = it.getInt(KEY_SECTION)
            openTitle = it.getString(KEY_TITLE)
            openPage = it.getInt(KEY_PAGE, -1)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_AGE, ageIndex)
        outState.putInt(KEY_SECTION, section)
        outState.putString(KEY_TITLE, openTitle)
        // The page being read, so a theme switch or a turn of the phone comes back to the same page and picture
        outState.putInt(KEY_PAGE, book?.currentPage ?: openPage)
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
        colourGrid = view.findViewById<RecyclerView>(R.id.rvColourPictures).apply {
            // Pictures two to a row on a phone, more on wider screens
            val columns = (resources.configuration.screenWidthDp / 170).coerceIn(2, 6)
            layoutManager = GridLayoutManager(context, columns)
            adapter = colourPictures
        }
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
        poem = PoemReader(
            view.findViewById(R.id.poemPlayer), settings, clips!!,
            warnIfQuiet = ::warnIfQuiet,
            turn = { step -> neighbour(step)?.let(::open) },
            onBack = ::close,
            onSay = ::say,
            hasColour = { ColourPlan.of(requireContext(), it) != null },
            playColour = { openColour(it, null) },
        )
        book = StoryBook(
            view.findViewById(R.id.readReader), stage!!, clips!!, { player }, ::tappableWords,
            colourAsk = { slug -> colourTask(slug)?.let { (task, spec) -> task.ask(spec.thing) } },
            playColour = { slug, then -> openColour(slug, then) },
        )
        colour = ColourStudio(view as FrameLayout, clips!!, standalone = true, onBack = { closeColour() })
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, back)

        showSection()
        // A title kept open across a turn of the phone stays shut if it was locked since.
        openTitle?.let { title ->
            val titles = if (section == SECTION_POEM) group.poems else group.stories
            if (isLocked(titles.indexOf(title), title)) openTitle = null else open(title)
        }
    }

    /**
     * The Read tab reads in the language picked on the Learn tab: Hindi or Telugu when the Learn tab's
     * Indian languages are on and that language has stories and rhymes, otherwise English.
     */
    private fun followLearnLanguage() {
        if (view == null) return
        val name = if (settings.advanceLearn) {
            Alphabets.all[settings.advanceLanguage.coerceIn(1, Alphabets.all.lastIndex)].name
        } else ReadLanguage.nameOf(ReadLanguage.ENGLISH)
        val wanted = if (ReadLanguage.isReady(name)) name else ReadLanguage.nameOf(ReadLanguage.ENGLISH)
        if (ReadLanguage.nameOf(ReadLanguage.code) != wanted) switchLanguage(wanted)
    }

    /** Shows the stories, rhymes and games of another language, from its first level. */
    private fun switchLanguage(name: String) {
        val view = view ?: return
        closeGame()
        if (openTitle != null) close()
        ReadLanguage.select(name)
        clips?.setLanguage()
        player?.setLanguage()
        ageIndex = 0
        play?.setCheers(readCheers())
        quiz?.setCheers(readCheers())
        setUpAges(view)
        showSection()
    }

    /** The levels of the language being read. */
    private fun levels(): List<AgeGroup> = ReadingCatalogue.groupsFor(requireContext(), ReadLanguage.code)

    private fun setUpAges(view: View) {
        val ages = view.findViewById<RadioGroup>(R.id.ageGroups)
        val inRow = ages.orientation == RadioGroup.HORIZONTAL
        val gap = (6 * resources.displayMetrics.density).toInt()
        // Every chip gets the width of the widest name, so no name wraps and they line up.
        val chipWidth = chipWidth()
        ages.removeAllViews()
        ageIndex = ageIndex.coerceIn(levels().indices)
        levels().forEachIndexed { index, age ->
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
        // Sized each time the row gets a new width: it may have none yet when the screen is built
        scroll.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) scroll.post { sizeChips(scroll, ages, least, gap) }
        }
    }

    private fun sizeChips(scroll: android.widget.HorizontalScrollView, ages: RadioGroup, least: Int, gap: Int) {
        val room = scroll.width - scroll.paddingLeft - scroll.paddingRight
        if (room <= 0) return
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

    /** The width that fits the longest group name and its ages line on one line each. */
    private fun chipWidth(): Int {
        val probe = layoutInflater.inflate(R.layout.item_age_group, null, false) as RadioButton
        val paint = probe.paint
        val widest = levels().maxOf { age ->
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
        prefetchClass()
        val titles = when (section) {
            SECTION_POEM -> group.poems
            SECTION_STORY -> group.stories
            else -> emptyList()
        }
        submitTitles(titles)
        list?.scrollToPosition(0)
        list?.isVisible = titles.isNotEmpty()
        val game = if (section == SECTION_QUIZ || section == SECTION_PLAY) gameFile() else null
        val colouring = section == SECTION_COLOUR
        colourGrid?.isVisible = colouring
        if (colouring) {
            colourPictures.submit(ColourPictures.forLevel(Drawings.all(requireContext()).values, ReadGames.level(group)))
            colourGrid?.scrollToPosition(0)
        }
        soon?.isVisible = titles.isEmpty() && game == null && !colouring
        gameCard?.isVisible = game != null
        view?.findViewById<View>(R.id.readCreateCard)?.isVisible = section == SECTION_STORY && ReadLanguage.isEnglish
        if (game != null) showGameCard()
    }

    private fun submitTitles(titles: List<String>) {
        val ready = readyFiles()
        titleAdapter.submit(titles.mapIndexed { i, title ->
            val liked = section == SECTION_POEM && ReadingCatalogue.slug(title) in settings.favouritePoems
            ReadTitleAdapter.Item(title, fileName(title) in ready, if (isLocked(i, title)) cost() else 0, liked)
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
        Coins.LOCKS_ON && ReadLanguage.isEnglish && ageIndex < COIN_LEVELS && (section == SECTION_STORY || section == SECTION_POEM) &&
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
            com.skd.dictionary.utils.Glass.alert(context)
                .setTitle(R.string.unlock_login_title)
                .setMessage(R.string.unlock_login_message)
                .setPositiveButton(R.string.coins_login) { _, _ ->
                    startActivity(
                        android.content.Intent(context, com.skd.dictionary.activity.LoginActivity::class.java)
                            .putExtra(com.skd.dictionary.activity.LoginActivity.EXTRA_REQUIRED, true)
                    )
                }
                .setNegativeButton(R.string.coins_not_now, null)
                .create().also { com.skd.dictionary.utils.Glass.style(it); unlockDialog = it }.show()
            return
        }
        val coins = Coins.get(context)
        val cost = cost()
        if (coins.balance < cost) {
            com.skd.dictionary.utils.Glass.alert(context)
                .setTitle(getString(R.string.unlock_title, title))
                .setMessage(resources.getQuantityString(R.plurals.unlock_short, cost, cost))
                .setPositiveButton(R.string.coins_ok, null)
                .create().also { com.skd.dictionary.utils.Glass.style(it); unlockDialog = it }.show()
            return
        }
        com.skd.dictionary.utils.Glass.alert(context)
            .setTitle(getString(R.string.unlock_title, title))
            .setMessage(resources.getQuantityString(R.plurals.unlock_message, cost, cost, coins.balance))
            .setPositiveButton(R.string.unlock_yes) { _, _ ->
                if (coins.unlock(ReadingCatalogue.slug(title), cost) && view != null) {
                    showSection()
                    open(title)
                }
            }
            .setNegativeButton(R.string.unlock_not_now, null)
            .create().also { com.skd.dictionary.utils.Glass.style(it); unlockDialog = it }.show()
    }

    /** The quiz or play file of this age group, when it has one. */
    private fun gameFile(): String? {
        val kind = if (section == SECTION_QUIZ) "quiz" else "play"
        val file = ReadGames.level(group) + ".txt"
        val files = requireContext().assets.list(ReadLanguage.path(kind)).orEmpty()
        return if (file in files) ReadLanguage.path("$kind/$file") else null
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
        play?.onAllDone = { showAllDone() }
        create = CreateStoryScreen(view.findViewById(R.id.readCreate), clips) { closeGame() }
        view.findViewById<View>(R.id.btnGameStart).setOnClickListener { startGame() }
        view.findViewById<View>(R.id.readCreateCard).setOnClickListener {
            player?.pause()
            KidRecord.begin(requireContext(), KidRecord.CREATE)
            create?.open(ReadGames.level(group))
            updateBack()
        }
    }

    /** What is said for a right answer, a wrong one, and at the end. */
    private fun readCheers(): Map<String, List<String>> = try {
        ReadGames.parseCheers(requireContext().assets.open(ReadLanguage.withFallback(requireContext(), "cheers.txt")).bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        emptyMap()
    }

    private fun startGame() {
        val context = context ?: return
        val level = ReadGames.level(group)
        val isQuiz = section == SECTION_QUIZ
        // The questions come only from the question file online, kept on the phone and fetched
        // again each day, with questions this child has had before only once the rest are used up
        val path = "${ReadLanguage.code}/${if (isQuiz) "quiz" else "play"}_$level.txt"
        val have = QuestionFile.rows(context, path)
        if (!fetchedToday) {
            // First game since the app opened: check for today's file before playing
            fetchedToday = true
            QuestionFile.ensure(context, path) { if (isAdded) startGame() }
            return
        }
        val rows = QuestionFile.rows(context, path)
        val text = rows.joinToString("\n")
        val questions = if (isQuiz) ReadGames.parseQuiz(text) else emptyList()
        val rounds = if (isQuiz) emptyList() else ReadGames.parsePlay(text)
        if (questions.isEmpty() && rounds.isEmpty()) {
            showNoQuestions()
            return
        }
        warnIfQuiet()
        if (isQuiz) {
            KidRecord.begin(context, KidRecord.QUIZ)
            quiz?.scoreKey = "quiz_${ReadLanguage.code}_$level"
            quiz?.scoreLabel = "Quiz · ${level.uppercase()}"
            val picked = QuestionDiary.fresh(context, "quiz_${ReadLanguage.code}_$level", questions.distinctBy { it.prompt }, GAME_ROUNDS) { it.prompt }
            if (picked.isEmpty()) {
                closeGame()
                showAllDone()
                return
            }
            quiz?.start(picked)
        }
        else play?.open(level, rounds)
        updateBack()
    }

    /** No questions on the phone yet (no internet so far): a friendly word, and try again. */
    private var fetchedToday = false

    /** Every question of this set has been had: new ones come with tomorrow's file. */
    fun showAllDone() {
        val context = context ?: return
        clips?.say(getString(R.string.questions_all_done_title))
        AlertDialog.Builder(context)
            .setTitle("🏆 " + getString(R.string.questions_all_done_title))
            .setMessage(R.string.questions_all_done)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun showNoQuestions() {
        val context = context ?: return
        clips?.say(getString(R.string.questions_none_title))
        AlertDialog.Builder(context)
            .setTitle("🌈 " + getString(R.string.questions_none_title))
            .setMessage(if (QuestionFile.lastProblem == QuestionFile.Problem.OFFLINE) R.string.questions_none else R.string.questions_unreachable)
            .setPositiveButton(R.string.questions_try_again) { _, _ ->
                QuestionFile.refresh(context, force = true) { ok -> if (ok && isAdded) startGame() else if (isAdded) showNoQuestions() }
            }
            .setNegativeButton(R.string.questions_later, null)
            .show()
    }

    private fun closeGame() {
        context?.let { KidRecord.end(it) }
        quiz?.close()
        play?.close()
        create?.close()
        updateBack()
    }

    private fun folder() = ReadLanguage.path(folderName())

    private fun fileName(title: String) = ReadingCatalogue.slug(title) + ".txt"

    /** The files of this section that have been added to the assets. */
    private fun readyFiles(): Set<String> =
        requireContext().assets.list(folder()).orEmpty().toSet()

    /** On Wi-Fi, gets the chosen class's stories and rhymes ready before one is opened. */
    private fun prefetchClass() {
        val context = context ?: return
        ContentPacks.prefetch(context, ReadLanguage.code, ReadGames.level(group))
    }

    /**
     * When [title]'s recording is in its class's download pack and that pack isn't on the phone,
     * asks a grown-up to download it, like Lingokids, and returns true. The texts and pictures are
     * always in the app, so "Read without the voice" still opens it.
     */
    private fun askToDownload(title: String): Boolean {
        if (section != SECTION_POEM && section != SECTION_STORY) return false
        val context = context ?: return false
        val pack = ContentPacks.forLevel(context, ReadLanguage.code, ReadGames.level(group)) ?: return false
        if (pack.name in readWithoutVoice || ContentPacks.isReady(context, pack.name)) return false
        // The starter titles of each class are read aloud from the app itself
        val slug = ReadingCatalogue.slug(title)
        if (ContentPacks.exists(context, ReadLanguage.path("audio/${folderName()}/$slug.ogg"))) return false
        val size = ContentPacks.megabytes(pack.bytes)
        val ask = if (ContentPacks.onWifi(context)) R.string.pack_ask else R.string.pack_ask_data
        packDialog?.dismiss()
        com.skd.dictionary.utils.Glass.alert(context)
            .setTitle(R.string.pack_ask_title)
            .setMessage(getString(ask, group.name, size))
            .setPositiveButton(R.string.pack_download) { _, _ -> downloadFor(pack, title) }
            .setNegativeButton(R.string.pack_read_without) { _, _ ->
                readWithoutVoice += pack.name
                open(title)
            }
            .create().also { com.skd.dictionary.utils.Glass.style(it); packDialog = it }.show()
        return true
    }

    /** Downloads [pack] and opens [title] once it is on the phone. */
    private fun downloadFor(pack: ContentPacks.Pack, title: String) {
        val context = context ?: return
        waitingPack = pack.name
        waitingTitle = title
        waitingSection = section
        waitingClass = group.name
        ContentPacks.addListener(context, packListener)
        Toast.makeText(context, getString(R.string.pack_downloading, group.name), Toast.LENGTH_SHORT).show()
        ContentPacks.download(context, listOf(pack.name)) {
            if (waitingPack == pack.name) {
                waitingPack = null
                this.context?.let { c -> Toast.makeText(c, R.string.pack_failed, Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun open(title: String) {
        val view = view ?: return
        if (fileName(title) !in readyFiles()) return
        if (askToDownload(title)) return
        openTitle = title
        val words = requireContext().assets
            .open("${folder()}/${fileName(title)}")
            .bufferedReader()
            .use { it.readText().trim() }
        openWords = words
        KidRecord.opened(requireContext(), if (section == SECTION_POEM) "poem" else "story", title)
        KidRecord.begin(requireContext(), if (section == SECTION_POEM) KidRecord.RHYMES else KidRecord.STORIES)
        if (section == SECTION_POEM) {
            poem?.open(ReadingCatalogue.slug(title), title, words, neighbour(-1) != null, neighbour(1) != null)
            updateBack()
            return
        }
        view.findViewById<TextView>(R.id.tvReadTitle).text = title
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
        // A story with a book plan opens as a picture book, page by page
        val plan = bookPlan(ReadingCatalogue.slug(title))
        if (openPage >= 0) { book?.resumePage = openPage; openPage = -1 }
        if (plan != null && plan.pages.isNotEmpty()) book?.open(ReadingCatalogue.slug(title), words, plan) else book?.close()
        view.findViewById<View>(R.id.btnReadNext).visibility =
            if (neighbour(1) != null) View.VISIBLE else View.INVISIBLE
        updateBack()
    }

    /** How story [name] is laid out as a picture book, when it has a plan. */
    private fun bookPlan(name: String): StoryBookPlan? = try {
        StoryBooks.parse(requireContext().assets.open(ReadLanguage.path("book/$name.txt")).bufferedReader().use { it.readText() })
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

    /** Gets the open story ready to read. */
    private fun loadReading() {
        val title = openTitle ?: return
        player?.load(folderName(), ReadingCatalogue.slug(title), title, openWords)
    }

    private fun close() {
        if (colour?.isOpen == true) return closeColour()
        if (play?.backToMenu() == true) return
        if (quiz?.isOpen == true || play?.isOpen == true || create?.isOpen == true) return closeGame()
        player?.stop()
        book?.close()
        poem?.close()
        context?.let { KidRecord.end(it) }
        openTitle = null
        reader?.isVisible = false
        // A heart given or taken in the poem shows in the list
        if (section == SECTION_POEM) submitTitles(group.poems)
        updateBack()
    }

    /** Called by the screen as tabs change, so Back only closes a story that can be seen. */
    fun setOnScreen(visible: Boolean) {
        onScreen = visible
        if (visible) followLearnLanguage()
        if (!visible) {
            player?.pause()
            poem?.pause()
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

    /**
     * The nearest story or poem of the list that can be read before the open one ([step] -1) or
     * after it ([step] 1), passing over locked ones; null when there is none that way.
     */
    private fun neighbour(step: Int): String? {
        val titles = if (section == SECTION_POEM) group.poems else group.stories
        val ready = readyFiles()
        val at = titles.indexOf(openTitle)
        if (at < 0) return null
        return generateSequence(at + step) { it + step }
            .takeWhile { it in titles.indices }
            .map { it to titles[it] }
            .firstOrNull { (i, title) -> fileName(title) in ready && !isLocked(i, title) }?.second
    }

    private fun setUpReadAloud(view: View) {
        player = ReadAloudPlayer(requireContext(), object : ReadAloudPlayer.Listener {
            override fun onPart(part: SpokenPart?) = showPart(part)
            override fun onPlayingChanged(playing: Boolean) = showPlaying(playing)
            override fun onFinished() {
                showPlaying(false)
                book?.onFinished()
            }
        })
        view.findViewById<View>(R.id.btnReadPlay).setOnClickListener {
            // During a story book's question the button hears the quiz; at its end it reads again
            if (book?.playPressed() == true) return@setOnClickListener
            if (player?.isPlaying != true) warnIfQuiet()
            player?.toggle()
        }
        view.findViewById<View>(R.id.btnReadRestart).setOnClickListener {
            warnIfQuiet()
            player?.restart()
        }
        view.findViewById<View>(R.id.btnReadNext).setOnClickListener {
            if (book?.skipPressed() == true) return@setOnClickListener
            val next = neighbour(1) ?: return@setOnClickListener
            open(next)
            player?.play()
        }
    }

    private fun showPlaying(playing: Boolean) {
        val view = view ?: return
        stage?.setPlaying(playing, withNotes = false)
        book?.underVoice(playing)
        view.findViewById<ImageView>(R.id.ivReadPlay)
            .setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        view.findViewById<TextView>(R.id.tvReadPlay)
            .setText(if (playing) R.string.read_pause else R.string.read_to_me)
        book?.relabel()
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
        poem?.pause()
        clips?.stopSpeaking()
        play?.pause()
        create?.stopTelling()
        book?.pauseSound()
    }

    override fun onResume() {
        super.onResume()
        followLearnLanguage()
        if (onScreen) book?.resumeSound()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) followLearnLanguage()
    }

    private fun updateBack() {
        back.isEnabled = onScreen && (openTitle != null || colour?.isOpen == true || quiz?.isOpen == true || play?.isOpen == true || create?.isOpen == true)
    }

    // ---- colour games ---------------------------------------------------------------------------

    /** The colour game of story or rhyme [slug] and its picture, when it has one. */
    private fun colourTask(slug: String): Pair<ColourTask, DrawingSpec>? {
        val context = context ?: return null
        val task = ColourPlan.of(context, slug) ?: return null
        val spec = task.spec(Drawings.all(context)) ?: return null
        return task to spec
    }

    /** Plays the colour game of [slug] over the story or rhyme; [then] runs when it is finished. */
    private fun openColour(slug: String, then: (() -> Unit)?) {
        val (task, spec) = colourTask(slug) ?: return
        player?.pause()
        poem?.pause()
        val done: (Int) -> Unit = {
            closeColour()
            then?.invoke()
        }
        val mode = when {
            task.free -> ColourStudio.Mode.FREE
            task.level == "ukg" -> ColourStudio.Mode.MATCH_ALL
            else -> ColourStudio.Mode.MATCH
        }
        colour?.paint(spec, mode, done)
        KidRecord.begin(requireContext(), KidRecord.COLOURING)
        updateBack()
    }

    /** Colouring section: [spec] to colour in, the way of this age group. */
    private fun colourIn(spec: DrawingSpec) {
        val mode = when (ReadGames.level(group)) {
            "nursery" -> ColourStudio.Mode.FREE
            "lkg" -> ColourStudio.Mode.MATCH
            else -> ColourStudio.Mode.MATCH_ALL
        }
        colour?.paint(spec, mode) { closeColour() }
        KidRecord.begin(requireContext(), KidRecord.COLOURING)
        updateBack()
    }

    private fun closeColour() {
        // Back to the story or rhyme it came from, or out of colouring
        context?.let { c -> if (openTitle != null) KidRecord.begin(c, if (section == SECTION_POEM) KidRecord.RHYMES else KidRecord.STORIES) else KidRecord.end(c) }
        colour?.close()
        clips?.stopSpeaking()
        updateBack()
    }

    /** The unlock question, closed with the screen so it can't leak when the phone is turned. */
    private var unlockDialog: AlertDialog? = null

    override fun onDestroyView() {
        super.onDestroyView()
        unlockDialog?.dismiss()
        unlockDialog = null
        packDialog?.dismiss()
        packDialog = null
        ContentPacks.removeListener(packListener)
        Coins.get(requireContext()).removeListener(refreshLocks)
        player?.release()
        player = null
        poem?.release()
        poem = null
        clips?.release()
        clips = null
        wordVoice?.release()
        wordVoice = null
        book?.release()
        book = null
        colour?.close()
        colour = null
        quiz = null
        play = null
        create?.release()
        create = null
        stage = null
        gameCard = null
        highlight = null
        list = null
        colourGrid = null
        soon = null
        reader = null
    }

    private companion object {
        /** Packs a grown-up chose to read without the voice, so the question isn't asked again this time. */
        val readWithoutVoice = mutableSetOf<String>()
        /** Nursery, LKG and UKG: the levels with extra titles to open with coins. */
        const val COIN_LEVELS = 3
        const val SECTION_POEM = 0
        const val SECTION_STORY = 1
        const val SECTION_PLAY = 2
        const val SECTION_QUIZ = 3
        const val SECTION_COLOUR = 4
        const val GAME_ROUNDS = 10
        const val KEY_AGE = "read_age"
        const val KEY_SECTION = "read_section"
        const val KEY_TITLE = "read_title"
        const val KEY_PAGE = "read_page"
        const val WORD_GLOW_MS = 900L
        val WORD = Regex("[A-Za-z][A-Za-z'’-]*")
    }
}
