package com.skd.dictionary.fragment

import androidx.appcompat.widget.AppCompatTextView
import android.animation.ObjectAnimator
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.content.Context
import android.content.res.Configuration
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import com.skd.dictionary.R
import com.skd.dictionary.utils.BookActivity
import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadAloudPlayer
import com.skd.dictionary.utils.ReadLanguage
import com.skd.dictionary.utils.SpokenPart
import com.skd.dictionary.utils.StoryBookPlan
import com.skd.dictionary.utils.StoryBooks
import com.skd.dictionary.view.StoryStageView

/**
 * A story read as a picture book: one page at a time, each with its own big picture that slides
 * in as the page turns, a soft sound of the place behind it, and things to do (act it out, find
 * or count something in the picture, guess what happens). Stars are earned for each, and the
 * book ends with two questions and an award. While the story is read aloud the pages turn by
 * themselves; on a page with something to do, the reading waits until it is done (or Next is
 * tapped), then goes on.
 */
class StoryBook(
    private val reader: View,
    private val stage: StoryStageView,
    private val clips: ClipPlayer,
    private val player: () -> ReadAloudPlayer?,
    private val tappable: (String) -> SpannableString,
    /** The ask of the colour game of story [String], or null when it has none. */
    private val colourAsk: (String) -> String? = { null },
    /** Opens the colour game of story [String]; the function runs when it is done. */
    private val playColour: (String, () -> Unit) -> Unit = { _, then -> then() },
) {
    private val context = reader.context
    private val bar: View = reader.findViewById(R.id.readBookBar)
    private val counter: TextView = reader.findViewById(R.id.tvPageCount)
    private val starsView: TextView = reader.findViewById(R.id.tvBookStars)
    private val text: TextView = reader.findViewById(R.id.tvReadText)
    private val settings = com.skd.dictionary.utils.AppSettings(reader.context)
    /** The comic or book switch beside the story's title. */
    private val styleSwitch: View? = reader.findViewById(R.id.readStyle)
    private val comicChip: View? = reader.findViewById(R.id.btnStyleComic)
    private val bookChip: View? = reader.findViewById(R.id.btnStyleBook)
    private val card: View = reader.findViewById(R.id.readActivity)
    private val picture: TextView = reader.findViewById(R.id.tvActPicture)
    private val prompt: TextView = reader.findViewById(R.id.tvActPrompt)
    private val answers: LinearLayout = reader.findViewById(R.id.actAnswers)
    private val feedback: TextView = reader.findViewById(R.id.tvActFeedback)
    /** The framed picture, with the words over it; null sideways, where the words have their own column. */
    private val frame: View? = reader.findViewById(R.id.readCard)
    private val textPanel: View = reader.findViewById(R.id.readScroll)
    private val controls: View = reader.findViewById(R.id.readControls)

    // The parts of a picture-book page inside the card (the upright reader), laid out like the
    // school reader and the comic the user gave as reference
    private val foot: View? = reader.findViewById(R.id.readFoot)
    private val listenLabel: TextView? = reader.findViewById(R.id.tvListenWords)
    private val bookmark: android.widget.ImageView? = reader.findViewById(R.id.btnBookmark)
    private val strip: View? = reader.findViewById(R.id.readStrip)
    private val stripPrompt: TextView? = reader.findViewById(R.id.tvStripPrompt)
    private val stripThings: LinearLayout? = reader.findViewById(R.id.stripThings)
    private val ask: View? = reader.findViewById(R.id.readAsk)
    private val askBadge: TextView? = reader.findViewById(R.id.tvAskBadge)
    private val askTitle: TextView? = reader.findViewById(R.id.tvAskTitle)
    private val askLine: TextView? = reader.findViewById(R.id.tvAskLine)
    private val askSmall: TextView? = reader.findViewById(R.id.tvAskSmall)
    private val askAnswers: LinearLayout? = reader.findViewById(R.id.askAnswers)
    private val bubble: TextView? = reader.findViewById(R.id.readBubble)
    private val inset: View? = reader.findViewById(R.id.readComicInset)
    private val insetPicture: android.widget.ImageView? = reader.findViewById(R.id.ivComicInset)
    private val sound: TextView? = reader.findViewById(R.id.tvComicSound)
    private val dashes: LinearLayout? = reader.findViewById(R.id.pageDashes)
    private val prevButton: View = reader.findViewById(R.id.btnPagePrev)
    private val nextButton: View = reader.findViewById(R.id.btnPageNext)
    /** The page lays its parts out in its card: the upright reader. */
    private val inCard: Boolean get() = frame != null
    /** What the child is asked now, for the voice. */
    private var askText = ""
    /** A question with answers is on the page (in place of the words). */
    private var asking = false
    /** The play button and the button beside it as the reader had them, before a question changed them. */
    private var skipShown = View.VISIBLE
    private val marks get() = context.getSharedPreferences("story_bookmarks", Context.MODE_PRIVATE)

    private var plan: StoryBookPlan? = null
    private var name = ""
    private var words = ""
    private var ranges: List<IntRange> = emptyList()

    /** The story's one letter size, kept as its pages turn. */
    private var storySize = 0f
    /** True while the words are fitted to the longest pages of all the stories, not only this one. */
    private var measureAll = true
    private var page = 0

    /** The page shown now, kept across a theme switch or a turn of the phone. */
    val currentPage: Int get() = if (plan != null) page else -1

    /** A page to open on next time instead of the first (or bookmarked) one, used once. */
    var resumePage = -1
    /** The end question being asked, or -1 while on the pages. */
    private var question = -1
    /**
     * The things to do come after the story, before the quiz, so every story page looks the same:
     * [practice] is true on one of them, showing again the page it belongs to.
     */
    private var practice = false
    private var practiceIndex = 0
    private val practicePages: List<Int>
        get() = if (inCard) emptyList()
        else plan?.pages?.indices?.filter { plan!!.pages[it].activities.isNotEmpty() }.orEmpty()
    private var award = false
    private var stars = 0
    private val done = mutableSetOf<String>()
    /** True when the reading stopped at a page with something to do, to go on after it. */
    private var waiting = false
    private var highlight: BackgroundColorSpan? = null
    private var ambient: MediaPlayer? = null
    private var ambientWanted = false

    val isOpen: Boolean get() = plan != null

    init {
        if (frame != null) {
            // The words never lie over the painting: it has the top of the card to itself
            stage.cover = null
            // When the room for the page changes (a new screen, bigger letters), it is laid out again
            reader.findViewById<View>(R.id.readBottom)?.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop && plan != null) frame.post { layoutPage() }
            }
            reader.findViewById<View>(R.id.btnListenWords)?.setOnClickListener { listen() }
            bookmark?.setOnClickListener { toggleBookmark() }
            reader.findViewById<View>(R.id.btnStripHear)?.setOnClickListener { sayPrompt() }
            bubble?.background = com.skd.dictionary.view.SpeechBubbleDrawable(INK, 2.5f * density(), 10 * density())
            insetPicture?.clipToOutline = true
            insetPicture?.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, 8 * density())
                }
            }
            inset?.foreground = GradientDrawable().apply {
                setStroke((2.5f * density()).toInt(), INK)
                cornerRadius = 8 * density()
            }
        }
        comicChip?.setOnClickListener { chooseStyle(comic = true) }
        bookChip?.setOnClickListener { chooseStyle(comic = false) }
        reader.findViewById<View>(R.id.btnPageNext).setOnClickListener { next() }
        reader.findViewById<View>(R.id.btnPagePrev).setOnClickListener { back() }
        reader.findViewById<View>(R.id.btnActHear).setOnClickListener { sayPrompt() }
    }

    /** Opens [words], the story [name], as the book [plan] lays it out. */
    fun open(name: String, words: String, plan: StoryBookPlan) {
        this.name = name
        // The last page ends with the story's colour game
        val ask = colourAsk(name)
        this.plan = if (ask == null || plan.pages.isEmpty()) plan else plan.copy(
            pages = plan.pages.dropLast(1) + plan.pages.last().let { last ->
                last.copy(activities = last.activities + BookActivity(BookActivity.COLOUR, ask, "🎨"))
            }
        )
        this.words = words
        ranges = StoryBooks.pageRanges(this.plan!!, words)
        storySize = 0f
        page = 0
        question = -1
        practice = false
        practiceIndex = 0
        award = false
        stars = 0
        done.clear()
        waiting = false
        bar.isVisible = true
        // Only the picture book look now (the user asked to take the comic away)
        settings.comicStory = false
        styleSwitch?.isVisible = false
        markStyle()
        stage.quiet = frame != null
        stage.usePages(name, plan.pages.size)
        starsView.isVisible = true
        growStage(true)
        // A page the child kept with the bookmark opens first
        val kept = resumePage.takeIf { it in plan.pages.indices }
            ?: marks.getInt(name, -1).takeIf { it in plan.pages.indices } ?: 0
        resumePage = -1
        overflow = 0
        showPage(kept, forward = true, turn = false)
        startAmbient(plan.sound)
    }

    fun close() {
        if (plan == null) return
        plan = null
        styleSwitch?.isVisible = false
        stage.quiet = false
        plainBackground?.let { reader.background = it }
        plainBackground = null
        onDark(false)
        waiting = false
        bar.isVisible = false
        card.isVisible = false
        textPanel.isVisible = true
        controls.isVisible = true
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, WORD_SIZES.first())
        starsView.isVisible = false
        stage.clearTargets()
        resetCard()
        relabel()
        growStage(false)
        stopAmbient()
    }

    /** The picture is the heart of a book page, so the stage grows to show it whole. */
    private fun growStage(book: Boolean) {
        // In its framed card the picture fills the card: the card itself keeps one size
        if (frame != null) {
            if (book) frame.post { layoutPage() } else resetCard()
            return
        }
        stage.post {
            val params = stage.layoutParams
            // Phones turned sideways put the picture in its own column beside the words:
            // there it fills the column, keeping its shape on book pages.
            val column = stage.parent as? View
            val room = if (column != null && column !== reader && column.height > 0) {
                val density = context.resources.displayMetrics.density
                val barHeight = if (!book) 0 else if (bar.height > 0) bar.height else (52 * density).toInt()
                column.height - barHeight - (8 * density).toInt()
            } else 0
            params.height = if (room > 0) {
                if (book) minOf((stage.width * PICTURE_SHAPE).toInt(), room) else room
            } else if (book) {
                val fit = (stage.width * PICTURE_SHAPE).toInt()
                val most = (reader.height * 0.42f).toInt()
                if (most > 0) minOf(fit, most) else fit
            } else {
                context.resources.getDimensionPixelSize(R.dimen.read_stage_height)
            }
            stage.layoutParams = params
        }
    }

    private fun showPage(index: Int, forward: Boolean, turn: Boolean = true, fromReading: Boolean = false, practising: Boolean = false) {
        val plan = plan ?: return
        page = index.coerceIn(plan.pages.indices)
        question = -1
        practice = practising
        award = false
        val range = ranges[page]
        text.setText(tappable(words.substring(range.first, range.last + 1)), TextView.BufferType.SPANNABLE)
        (text.text as? Spannable)?.let { shortParagraphGaps(it) }
        highlight = null
        storyBackdrop()
        stage.showPage(page, forward)
        tint()
        if (turn) {
            clips.sound(ClipPlayer.PAGE)
            text.alpha = 0f
            text.translationX = (if (forward) 1 else -1) * 40 * density()
            text.animate().alpha(1f).translationX(0f).setDuration(320).start()
        }
        counter.text = if (practice) {
            context.getString(R.string.book_activity_count, practiceIndex + 1, practicePages.size)
        } else {
            context.getString(R.string.book_page_count, page + 1, plan.pages.size)
        }
        comicBits(words.substring(range.first, range.last + 1), page, null)
        showStars()
        showActivity()
        if (!fromReading && !practice) seekToPage()
    }

    /**
     * Gives the frame and the words' panel the colour of this page's picture: a pale wash of it,
     * or a dark one at night, so the page looks of a piece with its picture.
     */
    private fun tint() {
        val frame = frame ?: return
        if (plan != null) {
            lookCard()
            return
        }
        val colour = stage.pictureColour() ?: ContextCompat.getColor(context, R.color.primary)
        val base = ContextCompat.getColor(context, R.color.surface)
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val d = density()
        if (!settings.comicStory) {
            bookLook(colour, base, night, d)
            return
        }
        // A comic-book page, bright in daylight and at night alike like a printed comic: a panel
        // of the picture's colour with printed dots, an ink border and a hard shadow; the words in
        // a yellow caption box tilted a little, the painting framed in ink
        val ink = 0xFF141414.toInt()
        val panel = ColorUtils.blendARGB(0xFFFFFFFF.toInt(), colour, 0.38f)
        val shadow = 6 * d
        frame.background = com.skd.dictionary.view.ComicPageDrawable(
            fill = panel,
            dots = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(colour, ink, 0.3f), 0x55),
            ink = ink,
            border = 4 * d,
            radius = 14 * d,
            shadow = shadow,
            dotGap = 11 * d,
        )
        frame.setPadding((10 * d).toInt(), (10 * d).toInt(), (10 * d + shadow).toInt(), (10 * d + shadow).toInt())
        frame.elevation = 0f
        placeWords(top = true)
        textPanel.rotation = -1.2f
        textPanel.background = GradientDrawable().apply {
            setColor(0xFFFFE45C.toInt())
            setStroke((3 * d).toInt(), ink)
            cornerRadius = 4 * d
        }
        text.setTextColor(0xFF141414.toInt())
        text.typeface = storyFont()
        stage.comicBorder(ink, 4 * d)
    }

    /**
     * A picture book, like the readers children use in school: a cream page (cream at night too,
     * as a printed book is), a band of the picture's colour along the top, the painting first and
     * the words printed under it in a book face.
     */
    private fun bookLook(colour: Int, base: Int, night: Boolean, d: Float) {
        val frame = frame ?: return
        val paper = 0xFFFFFBEF.toInt()
        val band = ColorUtils.blendARGB(colour, 0xFF000000.toInt(), 0.1f)
        val sheet = GradientDrawable().apply {
            setColor(paper)
            setStroke((2 * d).toInt(), ColorUtils.blendARGB(paper, colour, 0.5f))
            cornerRadius = 18 * d
        }
        val top = GradientDrawable().apply {
            setColor(band)
            cornerRadii = floatArrayOf(18 * d, 18 * d, 18 * d, 18 * d, 0f, 0f, 0f, 0f)
        }
        frame.background = android.graphics.drawable.LayerDrawable(arrayOf(sheet, top)).apply {
            setLayerHeight(1, (10 * d).toInt())
            setLayerGravity(1, android.view.Gravity.TOP)
        }
        frame.setPadding((12 * d).toInt(), (20 * d).toInt(), (12 * d).toInt(), (12 * d).toInt())
        frame.elevation = 4 * d
        placeWords(top = false)
        textPanel.rotation = 0f
        textPanel.background = null
        text.setTextColor(0xFF2B2418.toInt())
        text.typeface = storyFont()
        stage.comicBorder(ColorUtils.blendARGB(paper, colour, 0.6f), 2 * d)
    }

    /** The words above the picture (a comic's caption) or under it (a picture book). */
    private fun placeWords(top: Boolean) {
        val params = textPanel.layoutParams as? android.widget.FrameLayout.LayoutParams ?: return
        val gravity = if (top) android.view.Gravity.TOP else android.view.Gravity.BOTTOM
        // The painting keeps more than half the page; long words get smaller letters, then scroll
        (textPanel as? com.skd.dictionary.view.CappedScrollView)?.maxShare = if (top) 0.45f else 0.48f
        if (params.gravity != gravity) {
            params.gravity = gravity
            textPanel.layoutParams = params
        }
    }

    /** Switches the pages between the comic book and the picture book look. */
    private fun chooseStyle(comic: Boolean) {
        if (settings.comicStory == comic) return
        settings.comicStory = comic
        // The other look has its own word box, so the sizes are worked out again
        storySize = 0f
        markStyle()
        tint()
        frame?.post {
            layoutPage()
            showAgain()
        }
    }

    private fun markStyle() {
        val comic = settings.comicStory
        comicChip?.isSelected = comic
        bookChip?.isSelected = !comic
    }

    /** Moves the reading to the first sentence of this page. */
    private fun seekToPage() {
        val reading = player() ?: return
        val parts = reading.spokenParts
        val first = parts.indexOfFirst { !it.isTitle && it.from >= ranges[page].first }
        if (first >= 0 && (page > 0 || reading.isPlaying)) reading.seekToPart(first)
    }

    fun next() {
        val plan = plan ?: return
        if (waiting) {
            waiting = false
            showPage(page + 1, forward = true)
            player()?.play()
            return
        }
        val acts = practicePages
        when {
            award -> Unit
            question == -1 && !practice && page < plan.pages.lastIndex -> showPage(page + 1, forward = true)
            // After the last page: the things to do, then the quiz
            question == -1 && !practice && acts.isNotEmpty() -> showPractice(0, forward = true)
            question == -1 && practice && practiceIndex < acts.lastIndex -> showPractice(practiceIndex + 1, forward = true)
            question < plan.quiz.lastIndex -> showQuestion(question + 1)
            else -> showAward()
        }
    }

    /** Thing to do [index], on the page it belongs to; the reading waits while it is done. */
    private fun showPractice(index: Int, forward: Boolean) {
        val acts = practicePages
        if (index !in acts.indices) return
        practiceIndex = index
        player()?.pause()
        showPage(acts[index], forward = forward, fromReading = true, practising = true)
        sayPrompt()
    }

    fun back() {
        val plan = plan ?: return
        waiting = false
        val acts = practicePages
        when {
            award && plan.quiz.isNotEmpty() -> showQuestion(plan.quiz.lastIndex)
            (award || question == 0) && acts.isNotEmpty() -> showPractice(acts.lastIndex, forward = false)
            award || question == 0 -> showPage(plan.pages.lastIndex, forward = false)
            question > 0 -> showQuestion(question - 1)
            practice && practiceIndex > 0 -> showPractice(practiceIndex - 1, forward = false)
            practice -> showPage(plan.pages.lastIndex, forward = false)
            page > 0 -> showPage(page - 1, forward = false)
        }
    }

    /** The reading moved on to [part]: turn the page with it, and light up the part. */
    fun onPart(part: SpokenPart?) {
        if (plan == null || question != -1 || award || practice) return
        val spannable = text.text as? Spannable
        highlight?.let { spannable?.removeSpan(it) }
        highlight = null
        if (part == null || part.isTitle || waiting) return
        val at = StoryBooks.pageAt(ranges, part.from)
        if (at != page) {
            val reading = player()
            if (at == page + 1 && reading?.isPlaying == true && undone().isNotEmpty()) {
                // Something to do here first: the reading waits for it
                waiting = true
                reading.pause()
                reading.seekToPart(reading.spokenParts.indexOf(part))
                nudge()
                return
            }
            showPage(at, forward = at > page, fromReading = true)
        }
        val range = ranges[page]
        val from = (part.from - range.first).coerceAtLeast(0)
        val to = (part.to - range.first).coerceAtMost(range.last - range.first + 1)
        val shown = text.text as? Spannable ?: return
        if (from >= to || to > shown.length) return
        // The pages are bright paper in both looks, day or night: a white glow on the comic's
        // yellow caption, a soft yellow on the book's cream page
        val glow = when {
            frame == null -> ContextCompat.getColor(context, R.color.read_highlight)
            settings.comicStory -> 0xFFFFFFFF.toInt()
            else -> 0xFFFFE49A.toInt()
        }
        highlight = BackgroundColorSpan(glow).also {
            shown.setSpan(it, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    /** The reading reached the end: on to the questions, once this page is done. */
    fun onFinished() {
        val plan = plan ?: return
        if (question != -1 || award || practice) return
        if (page == plan.pages.lastIndex && undone().isEmpty()) {
            text.postDelayed({ if (this.plan != null && question == -1 && !award && !practice) next() }, 900)
        }
    }

    private fun key(index: Int) = if (question >= 0) "q$question" else "p$page-$index"

    /** The things to do on this page that are not done yet, by their place on the page. */
    private fun undone(): List<Int> {
        val plan = plan ?: return emptyList()
        if (question >= 0) return if ("q$question" in done) emptyList() else listOf(0)
        // In the book card a page's thing to do sits in its foot, as in the user's reference
        if (!practice && !inCard) return emptyList()
        return plan.pages[page].activities.indices.filter { "p$page-$it" !in done }
    }

    private fun showActivity() {
        fillActivity()
        arrange()
    }

    /**
     * Lays the screen out for what is on it. The words stay over the picture while there is something
     * to do, and the buttons that read the story make room during a question; the award has no words
     * over the picture, as its card says it all.
     */
    private fun arrange() {
        if (inCard && plan != null) {
            arrangeCard()
            return
        }
        // The words stay on the picture while there is something to do; the award's card says it all
        // During the quiz the question card says it all, so the painting gets the whole page
        if (frame != null) textPanel.isVisible = !award && question < 0
        // On a short screen the read-aloud buttons wait while a page's activity is undone, so the
        // words, the picture and the activity all have room
        val busy = (tight || short) && card.isVisible && question < 0 && !award && undone().isNotEmpty()
        controls.isVisible = question < 0 && !award && !busy && !practice
        // On a short screen a finished activity steps aside after its cheer, so the page has room again
        if (short && card.isVisible && question < 0 && !award && undone().isEmpty()) {
            val shownPage = page
            card.postDelayed({
                if (page == shownPage && question < 0 && !award && undone().isEmpty() && card.isVisible) {
                    card.isVisible = false
                    arrange()
                }
            }, DONE_PAUSE_MS)
        }
        // Once the screen has its new layout, the words are fitted to the room on the card
        frame?.doOnPreDraw {
            fitWords()
            fitPicture()
        }
    }

    /** A small phone held upright: a page with an activity is short of room. */
    private val short: Boolean
        get() = frame != null && context.resources.configuration.let {
            // Big letters in the phone's settings make every card taller, so the screen counts as shorter
            it.screenHeightDp / it.fontScale.coerceAtLeast(1f) < SHORT_DP
        }

    /** A phone turned sideways: little height, so the answers sit two to a row. */
    private val tight: Boolean
        get() = frame == null && context.resources.configuration.screenHeightDp < TIGHT_DP

    /**
     * Makes the words of the page fit their panel whole: long pages get slightly smaller letters
     * rather than words a child would have to scroll to.
     */
    /** Sets the painting in the card's room under the words, with a small gap (all of it when the words are hidden). */
    private fun fitPicture() {
        if (frame == null) return
        if (plan != null) {
            stage.fitPicture(0, 0, fill = true)
            return
        }
        val gap = (8 * context.resources.displayMetrics.density).toInt()
        val words = textPanel.isVisible && textPanel.height > 0
        when {
            // The award: the painting takes the whole page
            !words -> stage.fitPicture(0, fill = true)
            // A picture book: the painting on top, the words printed under it
            !settings.comicStory -> stage.fitPicture(0, (stage.bottom - textPanel.top + gap).coerceAtLeast(0))
            // A comic: the caption box on top, the panel under it
            else -> stage.fitPicture((textPanel.bottom - stage.top + gap).coerceAtLeast(0))
        }
    }

    private fun fitWords() {
        val frame = frame ?: return
        if (plan != null) return
        val panel = textPanel as? com.skd.dictionary.view.CappedScrollView
        val width = text.width - text.paddingLeft - text.paddingRight
        if (width <= 0) return
        // The words may take up to their share of the card; on a short screen a long story gets a
        // little more of it, so its longest page is never cut, and the painting still keeps the rest
        val base = panel?.maxShare ?: 0.5f
        // One line spacing in every story and both looks
        text.setLineSpacing(LINE_GAP_DP * density(), 1f)
        var chosen = WORD_SIZES.last()
        var tallest = 0
        var room = 0
        // Every story gets the one size that fits the longest pages of all the stories; on a
        // phone too small for that, each story keeps one size that fits its own longest page
        measureAll = true
        var found = false
        for (attempt in 0..1) {
          if (found) break
          if (attempt == 1) measureAll = false
          for (share in listOf(base, base + 0.1f, base + 0.2f, base + 0.28f)) {
            room = ((frame.height - frame.paddingTop - frame.paddingBottom) * share).toInt() -
                textPanel.paddingTop - textPanel.paddingBottom -
                ((textPanel.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0) -
                // The caption's ink border and a little air, so the last line is never cut
                (20 * density()).toInt()
            if (room <= 0) return
            // One letter size and one word box for the whole story, set by its longest page, so
            // the words and the painting stay the same size as the pages turn
            chosen = WORD_SIZES.last()
            tallest = storyWordsHeight(chosen, width)
            var fits = false
            for (size in WORD_SIZES) {
                val h = storyWordsHeight(size, width)
                if (h <= room) {
                    chosen = size
                    tallest = h
                    fits = true
                    break
                }
            }
            // The size shared by all stories must still be easy to read; otherwise this story's own
            if (fits && attempt == 0 && chosen < SHARED_SMALLEST) fits = false
            if (fits) {
                if (panel != null && share != panel.maxShare) {
                    panel.maxShare = share
                    panel.requestLayout()
                }
                found = true
                break
            }
          }
        }
        // Never bigger than earlier pages of this story, so the letters keep one size
        if (storySize > 0f && chosen > storySize) {
            chosen = storySize
            tallest = storyWordsHeight(chosen, width)
        }
        storySize = chosen
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, chosen)
        text.minHeight = tallest.coerceAtMost(room)
    }

    /** One font for every story and both looks: the app's own, so it is the same on every phone. */
    private fun storyFont(): android.graphics.Typeface =
        androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter_600) ?: android.graphics.Typeface.DEFAULT_BOLD

    /** How tall the words of the story's longest page are at [sizeSp], padding included. */
    private fun storyWordsHeight(sizeSp: Float, width: Int, everyStory: Boolean = measureAll): Int {
        // Measured by the page's own text view, so the wrapping is exactly what the child sees
        val shown = text.text
        val oldSize = text.textSize
        val oldMin = text.minHeight
        text.minHeight = 0
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        val full = width + text.paddingLeft + text.paddingRight
        var most = 0
        val pages = ranges.map { words.substring(it.first, it.last + 1) } + (if (everyStory) longestPages(context) else emptyList())
        for (page in pages) {
            text.text = android.text.SpannableString(page).also { shortParagraphGaps(it) }
            text.measure(
                View.MeasureSpec.makeMeasureSpec(full, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            most = maxOf(most, text.measuredHeight)
        }
        text.setText(shown, TextView.BufferType.SPANNABLE)
        text.setTextSize(TypedValue.COMPLEX_UNIT_PX, oldSize)
        text.minHeight = oldMin
        return most
    }

    private fun fillActivity() {
        val plan = plan ?: return
        stage.clearTargets()
        val list = when {
            question >= 0 -> listOf(plan.quiz[question])
            practice || inCard -> plan.pages[page].activities
            else -> emptyList()
        }
        if (inCard) {
            card.isVisible = false
            fillCard(list)
            return
        }
        if (list.isEmpty()) {
            card.isVisible = false
            return
        }
        val index = undone().firstOrNull() ?: list.lastIndex
        val activity = list[index]
        card.isVisible = true
        picture.text = activity.picture.ifEmpty { if (question >= 0) "❓" else "💡" }
        picture.isVisible = activity.kind != BookActivity.PICK || question >= 0
        prompt.text = activity.prompt
        answers.removeAllViews()
        feedback.isVisible = false
        val key = key(index)
        if (key in done) {
            showFeedback(context.getString(R.string.book_great))
            return
        }
        when (activity.kind) {
            BookActivity.ACT -> addAnswer(context.getString(R.string.book_did_it), primary = true) {
                complete(key, context.getString(R.string.book_great))
            }
            BookActivity.PICK -> {
                val right = activity.answers.firstOrNull() ?: return
                activity.answers.shuffled().forEach { answer ->
                    addAnswer(answer) { view ->
                        if (answer == right) complete(key, context.getString(R.string.book_great))
                        else wrong(view)
                    }
                }
            }
            BookActivity.FIND -> {
                val all = (activity.answers + activity.picture).shuffled()
                stage.showTargets(all) { i, view ->
                    if (all[i] == activity.picture) {
                        stage.popTarget(view, gone = true)
                        complete(key, context.getString(R.string.book_found))
                    } else {
                        stage.popTarget(view, gone = false)
                        wrong(null)
                    }
                }
            }
            BookActivity.COLOUR -> addAnswer(context.getString(R.string.colour_time), primary = true) {
                player()?.pause()
                playColour(name) { complete(key, context.getString(R.string.book_great)) }
            }
            BookActivity.COUNT -> {
                var counted = 0
                stage.showTargets(List(activity.count) { activity.picture }) { _, view ->
                    if (!view.isClickable) return@showTargets
                    counted++
                    stage.popTarget(view, gone = true)
                    clips.sound(ClipPlayer.POP)
                    showFeedback(counted.toString())
                    clips.say(NUMBERS.getOrElse(counted - 1) { counted.toString() })
                    if (counted == activity.count) {
                        complete(key, context.getString(R.string.book_counted, counted))
                    }
                }
            }
        }
    }

    private fun showQuestion(index: Int) {
        val plan = plan ?: return
        if (index !in plan.quiz.indices) return showAward()
        question = index
        award = false
        practice = false
        highlight = null
        player()?.pause()
        stage.clearTargets()
        stage.showPage(plan.pages.lastIndex, forward = true)
        tint()
        clips.sound(ClipPlayer.PAGE)
        text.text = context.getString(R.string.book_quiz_time)
        counter.text = context.getString(R.string.book_quiz_count, index + 1, plan.quiz.size)
        comicBits("", plan.pages.lastIndex, context.getString(R.string.book_bubble_quiz))
        showActivity()
        sayPrompt()
    }

    private fun showAward() {
        if (plan == null) return
        award = true
        question = -1
        practice = false
        player()?.pause()
        stage.clearTargets()
        stage.sparkle(24)
        stage.cheer()
        clips.sound(ClipPlayer.SPARKLE)
        // The story's score: a star for each thing done and each question, kept with the best
        plan?.let { p ->
            val total = p.pages.sumOf { it.activities.size } + p.quiz.size
            val title = name.split('_').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
            if (total > 0) com.skd.dictionary.utils.KidRecord.score(context, "story_$name", "Story · $title", stars.coerceAtMost(total), total)
        }
        if (inCard) {
            awardCard()
            return
        }
        counter.text = "🏆"
        text.text = context.getString(R.string.book_award_title) + "\n" +
            context.getString(R.string.book_award_stars, stars)
        text.scaleX = 0.6f
        text.scaleY = 0.6f
        text.animate().scaleX(1f).scaleY(1f).setDuration(500)
            .setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
        card.isVisible = true
        picture.isVisible = true
        picture.text = "🏆"
        prompt.text = context.getString(R.string.book_award_title).removePrefix("🏆").trim() + "\n" +
            context.getString(R.string.book_award_stars, stars)
        arrange()
        feedback.isVisible = false
        answers.removeAllViews()
        addAnswer(context.getString(R.string.book_read_again), primary = true) {
            stars = 0
            done.clear()
            player()?.pause()
            player()?.seekToPart(0)
            showPage(0, forward = false)
        }
        clips.say(context.getString(R.string.book_award_title).removePrefix("🏆").trim())
    }

    private fun complete(key: String, message: String) {
        if (key in done) return
        done += key
        arrange()
        stars++
        clips.sound(ClipPlayer.CHIME)
        stage.sparkle(14)
        showStars(bounce = true)
        answers.removeAllViews()
        stripThings?.removeAllViews()
        askAnswers?.let { list -> for (i in 0 until list.childCount) list.getChildAt(i).isClickable = false }
        showFeedback(message)
        card.animate().scaleX(1.04f).scaleY(1.04f).setDuration(140).withEndAction {
            card.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }.start()
        card.postDelayed({
            if (plan == null) return@postDelayed
            when {
                question >= 0 -> next()
                undone().isNotEmpty() -> showActivity()
                waiting -> next()
            }
        }, AFTER_DONE_MS)
    }

    private fun wrong(view: View?) {
        clips.sound(ClipPlayer.BOOP)
        showFeedback(context.getString(R.string.book_try_again))
        view?.let { ObjectAnimator.ofFloat(it, View.TRANSLATION_X, 0f, -14f, 12f, -8f, 5f, 0f).setDuration(420).start() }
    }

    private fun showFeedback(message: String) {
        if (inCard && plan != null) {
            if (asking || award) {
                askSmall?.text = message
                askSmall?.isVisible = true
            } else {
                stripPrompt?.text = message
            }
            return
        }
        feedback.text = message
        feedback.isVisible = true
    }

    private fun showStars(bounce: Boolean = false) {
        starsView.text = context.getString(R.string.book_stars, stars)
        markBookmark()
        if (bounce) {
            starsView.animate().scaleX(1.5f).scaleY(1.5f).setDuration(160).withEndAction {
                starsView.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
            }.start()
        }
    }

    /** The reading waits here: the card bounces and says what to do. */
    private fun nudge() {
        if (inCard) {
            val shown = listOfNotNull(strip, ask).firstOrNull { it.isVisible } ?: frame ?: return
            shown.animate().translationY(-8 * density()).setDuration(160).withEndAction {
                shown.animate().translationY(0f).setDuration(220).start()
            }.start()
            sayPrompt()
            return
        }
        card.animate().translationY(-10 * density()).setDuration(160).withEndAction {
            card.animate().translationY(0f).setDuration(220).start()
        }.start()
        sayPrompt()
    }

    private fun sayPrompt() {
        if (inCard && plan != null) {
            if (askText.isEmpty()) return
            if (player()?.isPlaying == true) player()?.pause()
            clips.say(askText)
            return
        }
        if (!card.isVisible) return
        if (player()?.isPlaying == true) player()?.pause()
        clips.say(prompt.text.toString())
    }

    private fun addAnswer(label: String, primary: Boolean = false, onTap: (View) -> Unit) {
        val gap = (8 * density()).toInt()
        val button = AppCompatTextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (tight) 16f else 18f)
            setTypeface(typeface, Typeface.BOLD)
            minHeight = ((if (tight || short) 46 else 52) * density()).toInt()
            setPadding(gap * 2, gap, gap * 2, gap + (4 * density()).toInt())
            if (primary) {
                setBackgroundResource(R.drawable.bg_play_button)
                setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            } else {
                setBackgroundResource(R.drawable.bg_quiz_answer)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onTap(it) }
        }
        if ((tight || short) && !primary) {
            // Two answers to a row, so a question fits a short screen whole
            val last = answers.getChildAt(answers.childCount - 1) as? LinearLayout
            val row = last?.takeIf { it.tag == ANSWER_ROW && it.childCount < 2 } ?: LinearLayout(context).apply {
                tag = ANSWER_ROW
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
                weightSum = 2f
                answers.addView(this, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = gap
                })
            }
            val first = row.childCount == 0
            row.addView(button, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (!first) marginStart = gap
            })
            return
        }
        answers.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = gap
        })
    }

    private fun startAmbient(sound: String) {
        stopAmbient()
        ambientWanted = true
        ambient = try {
            context.assets.openFd("read/en/audio/ambient/${sound.ifEmpty { "calm" }}.ogg").use { file ->
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(file.fileDescriptor, file.startOffset, file.length)
                    isLooping = true
                    setVolume(AMBIENT_VOLUME, AMBIENT_VOLUME)
                    prepare()
                    start()
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Quiet while the screen is away; on again when it is back. */
    fun pauseSound() {
        try {
            ambient?.takeIf { it.isPlaying }?.pause()
        } catch (e: IllegalStateException) {
            // already gone
        }
    }

    fun resumeSound() {
        if (plan == null || !ambientWanted) return
        try {
            ambient?.start()
        } catch (e: IllegalStateException) {
            // already gone
        }
    }

    /** The voice leads: the background goes quieter while the story is being read. */
    fun underVoice(speaking: Boolean) {
        val level = if (speaking) AMBIENT_UNDER_VOICE else AMBIENT_VOLUME
        try {
            ambient?.setVolume(level, level)
        } catch (e: IllegalStateException) {
            // already gone
        }
    }

    private fun stopAmbient() {
        ambientWanted = false
        ambient?.release()
        ambient = null
    }

    // ---- The page in its card, like the reference pages ----

    /** The empty line between two paragraphs is a short gap, as in the user's reference. */
    private fun shortParagraphGaps(s: Spannable) {
        val gap = (4 * density()).toInt()
        var i = s.indexOf("\n\n")
        while (i >= 0) {
            s.setSpan(object : android.text.style.LineHeightSpan {
                override fun chooseHeight(t: CharSequence, start: Int, end: Int, spanstartv: Int, lineHeight: Int, fm: android.graphics.Paint.FontMetricsInt) {
                    if (end - start > 1) return
                    fm.ascent = -gap
                    fm.top = -gap
                    fm.descent = 0
                    fm.bottom = 0
                }
            }, i + 1, i + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            i = s.indexOf("\n\n", i + 2)
        }
    }

    /**
     * Behind the card, the page's own painting, blurred and darkened, so each story's screen takes
     * its colours from its picture and the white title stays easy to read.
     */
    private fun storyBackdrop() {
        if (!inCard) return
        val picture = stage.shownPicture
        if (picture == null) {
            stage.post { if (plan != null && stage.shownPicture != null) storyBackdrop() }
            return
        }
        if (plainBackground == null) plainBackground = reader.background ?: android.graphics.drawable.ColorDrawable(0)
        // A tiny copy stretched back up is a soft blur on every Android version
        val tiny = Bitmap.createScaledBitmap(picture, 24, 16, true)
        val soft = Bitmap.createScaledBitmap(tiny, 240, 160, true)
        val blur = android.graphics.drawable.BitmapDrawable(context.resources, soft).apply { isFilterBitmap = true }
        // The picture's own colour, made deep, over its blur: each story and page gets its own
        // colours (a desert page warm, a forest page green), dark enough that the white title and
        // page bar read clearly in light and dark mode alike
        var r = 0L; var g = 0L; var b = 0L
        for (x in 0 until tiny.width) for (y in 0 until tiny.height) {
            val c = tiny.getPixel(x, y); r += (c shr 16) and 255; g += (c shr 8) and 255; b += c and 255
        }
        val n = tiny.width * tiny.height
        val hsv = FloatArray(3)
        android.graphics.Color.RGBToHSV((r / n).toInt(), (g / n).toInt(), (b / n).toInt(), hsv)
        fun deep(value: Float, alpha: Int): Int {
            val c = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceIn(0.35f, 0.7f), value))
            return (alpha shl 24) or (c and 0xFFFFFF)
        }
        val shade = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(deep(0.30f, 0xB8), deep(0.36f, 0x99), deep(0.22f, 0xD0)))
        reader.background = android.graphics.drawable.LayerDrawable(arrayOf(blur, shade))
        onDark(true)
    }

    init {
        // When the room for the page changes after the page was laid out (a theme switch rebuilds
        // the screen and the system bars arrive a moment later), lay the page out again, so the
        // picture keeps its size in every theme
        reader.findViewById<View>(R.id.readBottom)?.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (plan != null && inCard && bottom - top != oldBottom - oldTop && bottom - top > 0) v.post { if (plan != null) layoutPage() }
        }
    }

    private val titleView: TextView? = reader.findViewById(R.id.tvReadTitle)
    private val backView: android.widget.ImageView? = reader.findViewById(R.id.btnReadBack)
    private var plainColours: List<android.content.res.ColorStateList?>? = null

    /** White title, stars and page counter on the dark story backdrop; their own colours otherwise. */
    private fun onDark(on: Boolean) {
        val views = listOf(titleView, starsView, counter)
        if (on) {
            if (plainColours == null) plainColours = views.map { it?.textColors } + listOf(backView?.imageTintList)
            views.forEach { it?.setTextColor(0xFFFFFFFF.toInt()) }
            backView?.imageTintList = android.content.res.ColorStateList.valueOf(0xFFFFFFFF.toInt())
        } else {
            val old = plainColours ?: return
            views.forEachIndexed { i, v -> old[i]?.let { v?.setTextColor(it) } }
            backView?.imageTintList = old.last()
            plainColours = null
        }
    }

    private var plainBackground: android.graphics.drawable.Drawable? = null

    /**
     * Lays the page out like the reference: the painting across the top at one size (three wide
     * by two high), the words under it at one letter size and line spacing, and a foot with
     * "Listen to the words" (a comic puts a small panel with a sound word beside a yellow caption).
     * The card keeps this size on every page of the story, the questions and the award too.
     */
    /** Extra room taken off the card when the page and its buttons came out taller than the screen. */
    private var overflow = 0

    /** After the page is laid out, checks that the card, page bar and buttons fit the screen: if
     *  big phone letters made them taller than measured, the card is made that much shorter. */
    private fun checkFit(body: View) {
        body.post {
            if (plan == null) return@post
            val child = (body as? ViewGroup)?.getChildAt(0) ?: return@post
            val over = child.height - body.height
            if (over > 0 && overflow < (200 * density()).toInt()) {
                overflow += over + (4 * density()).toInt()
                layoutPage()
            }
        }
    }

    private fun layoutPage() {
        val sheet = frame ?: return
        val plan = plan ?: return
        val body = reader.findViewById<View>(R.id.readBottom) ?: return
        if (sheet.width <= 0 || body.height <= 0) {
            sheet.post { if (this.plan != null) layoutPage() }
            return
        }
        val d = density()
        val pad = (8 * d).toInt()
        sheet.setPadding(pad, pad, pad, pad)
        val w = sheet.width - 2 * pad
        val comic = settings.comicStory
        val gap = (6 * d).toInt()
        val footH = (40 * d).toInt()
        val scale = context.resources.configuration.fontScale.coerceIn(1f, 1.15f)

        // The words: one face, one letter size and one line spacing in every story
        val insetW = if (comic) (w * 0.27f).toInt() else 0
        val textW = if (comic) w - insetW - gap else w
        if (comic) text.setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        else text.setPadding((10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
        text.typeface = storyFont()
        text.minHeight = 0
        // A question with three answers, or the award, takes the same room under the painting
        // (a little less on a very short screen, where its rows sit closer)
        val shortScreen = body.height < w * 1.35f
        val least = ((if (shortScreen) UNDER_TIGHT_DP else UNDER_DP) * d * scale).toInt()

        // The page bar and the reading buttons are always shown under the card, so they are
        // measured even before they first show
        fun tall(v: View): Int {
            val m = v.layoutParams as? ViewGroup.MarginLayoutParams
            if (v.height <= 0) v.measure(View.MeasureSpec.makeMeasureSpec(body.width, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            return (if (v.height > 0) v.height else v.measuredHeight) + (m?.topMargin ?: 0) + (m?.bottomMargin ?: 0)
        }
        val cardMargin = (sheet.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        // A little air at the bottom, so the yellow button's lip is never under the menu bar
        val room = body.height - tall(bar) - tall(controls) - cardMargin - (14 * d).toInt() - overflow
        // The painting three wide by two high, as in the reference
        val wanted = (w / PAGE_SHAPE).toInt()

        // The reference sizes first; a shorter screen takes a slightly smaller letter size (the
        // same on every page of the story) before the painting gets wider than two to one, and
        // only a very short screen trims the painting further
        // A tablet's wider page keeps the reference's look with letters in step with the page
        // (the same size on every page of the story, as on a phone)
        val wide = (w / d / 380f).coerceIn(1f, 1.45f)
        val sizes = (if (comic) listOf(COMIC_SP, COMIC_SP - 1, COMIC_SP - 2) else listOf(BOOK_SP, BOOK_SP - 1, BOOK_SP - 2, BOOK_SP - 3, BOOK_SP - 4))
            .map { kotlin.math.round(it * wide) }
        var sizeSp = sizes.first()
        var wordsH = 0
        var under = 0
        fun measure(size: Float) {
            sizeSp = size
            text.setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            androidx.core.widget.TextViewCompat.setLineHeight(text, (text.textSize * (if (comic) COMIC_LINE else BOOK_LINE)).toInt())
            wordsH = storyWordsHeight(size, textW - text.paddingLeft - text.paddingRight, everyStory = false)
            if (comic) wordsH = maxOf(wordsH, (insetW * 0.8f).toInt())
            under = (if (comic) gap else 0) + wordsH + footH
            if (under < least) {
                wordsH += least - under
                under = least
            }
        }
        for (size in sizes) {
            measure(size)
            if (room <= 0 || room - 2 * pad - under >= (w / SHORTEST_SHAPE).toInt()) break
        }
        // Still short of room: the painting gets shorter (wider) before any words are hidden
        val picH = (room - 2 * pad - under).coerceIn((w / TRIMMED_SHAPE).toInt(), wanted)
            .let { if (room - 2 * pad - under < it) maxOf(room - 2 * pad - under, (w / LAST_SHAPE).toInt()) else it }
        // Still too tall: the words' box gives way (its longest pages scroll), never below the
        // room a question needs, so the page bar and the buttons stay in view
        // Words are never hidden: on the very smallest phones the page scrolls a little instead
        fun place(v: View?, width: Int, height: Int, gravity: Int, top: Int, side: Int = 0) {
            v ?: return
            val lp = (v.layoutParams as? android.widget.FrameLayout.LayoutParams)
                ?: android.widget.FrameLayout.LayoutParams(width, height)
            lp.width = width
            lp.height = height
            lp.gravity = gravity
            lp.setMargins(side, top, side, 0)
            v.layoutParams = lp
        }
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        place(stage, match, picH, Gravity.TOP, 0)
        (textPanel as? com.skd.dictionary.view.CappedScrollView)?.maxShare = 1f
        if (comic) {
            place(textPanel, textW, wordsH, Gravity.TOP or Gravity.END, picH + gap)
            place(inset, insetW, wordsH, Gravity.TOP or Gravity.START, picH + gap)
        } else {
            place(textPanel, match, wordsH, Gravity.TOP, picH)
        }
        place(foot, match, footH, Gravity.TOP, picH + under - footH)
        place(strip, match, footH - (2 * d).toInt(), Gravity.TOP, picH + under - footH + (1 * d).toInt(), (2 * d).toInt())
        place(ask, match, under, Gravity.TOP, picH)
        bubble?.let { b ->
            b.maxWidth = (w * 0.46f).toInt()
            place(b, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END, (8 * d).toInt())
            (b.layoutParams as ViewGroup.MarginLayoutParams).marginEnd = (8 * d).toInt()
        }
        val params = sheet.layoutParams as LinearLayout.LayoutParams
        params.height = 2 * pad + picH + under
        params.weight = 0f
        sheet.layoutParams = params
        stage.post { stage.fitPicture(0, 0, fill = true) }
        checkFit(body)
    }

    /** Puts the card back as plain stories and poems use it: the words over the picture. */
    private fun resetCard() {
        val sheet = frame ?: return
        listOf(foot, strip, ask, bubble, inset).forEach { it?.isVisible = false }
        textPanel.isVisible = true
        val match = ViewGroup.LayoutParams.MATCH_PARENT
        stage.layoutParams = android.widget.FrameLayout.LayoutParams(match, match)
        textPanel.layoutParams = android.widget.FrameLayout.LayoutParams(match, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply {
            setMargins((8 * density()).toInt(), (8 * density()).toInt(), (8 * density()).toInt(), (8 * density()).toInt())
        }
        (textPanel as? com.skd.dictionary.view.CappedScrollView)?.maxShare = 0.5f
        textPanel.setBackgroundResource(R.drawable.bg_story_panel)
        textPanel.rotation = 0f
        text.setPadding((14 * density()).toInt(), (12 * density()).toInt(), (14 * density()).toInt(), (12 * density()).toInt())
        text.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        text.minHeight = 0
        sheet.setBackgroundResource(R.drawable.bg_story_frame)
        val pad = (5 * density()).toInt()
        sheet.setPadding(pad, pad, pad, pad)
        stage.pictureFrame(18 * density())
        val params = sheet.layoutParams as? LinearLayout.LayoutParams ?: return
        params.height = 0
        params.weight = 1f
        sheet.layoutParams = params
    }

    /** The card's look: cream paper with a white rim; the comic adds ink lines and a yellow caption. */
    private fun lookCard() {
        val sheet = frame ?: return
        val d = density()
        sheet.setBackgroundResource(R.drawable.bg_book_card)
        sheet.elevation = 6 * d
        textPanel.rotation = 0f
        text.typeface = storyFont()
        if (settings.comicStory) {
            textPanel.background = GradientDrawable().apply {
                setColor(0xFFFFE45C.toInt())
                setStroke((2.5f * d).toInt(), INK)
                cornerRadius = 8 * d
            }
            text.setTextColor(INK)
            stage.pictureFrame(10 * d, INK, 3 * d)
            listenLabel?.setText(R.string.book_listen_comic)
        } else {
            textPanel.background = null
            text.setTextColor(ContextCompat.getColor(context, R.color.book_ink))
            stage.pictureFrame(12 * d)
            listenLabel?.setText(R.string.book_listen_words)
        }
    }

    /** Shows what belongs on the card now: the words and the foot, a strip to do, or a question. */
    private fun arrangeCard() {
        val comic = settings.comicStory
        val strip = this.strip
        val doing = (practice || inCard) && !asking && !award && question < 0 &&
            plan?.pages?.getOrNull(page)?.activities?.isNotEmpty() == true
        ask?.isVisible = asking || award
        textPanel.isVisible = !(asking || award)
        inset?.isVisible = comic && !(asking || award)
        strip?.isVisible = doing
        foot?.isVisible = !(asking || award) && !doing
        controls.isVisible = true
        card.isVisible = false
        showBar()
        relabel()
    }

    /** The page bar: which page, a dash for each page, and the arrows dimmed where they lead nowhere. */
    private fun showBar() {
        val plan = plan ?: return
        val dashes = dashes ?: return
        val total = plan.pages.size
        val filled = if (question >= 0 || award || practice) total else page + 1
        val d = density()
        if (dashes.childCount != total) {
            dashes.removeAllViews()
            repeat(total) { i ->
                dashes.addView(View(context).apply { setBackgroundResource(R.drawable.bg_page_dash) },
                    LinearLayout.LayoutParams((22 * d).toInt(), ViewGroup.LayoutParams.MATCH_PARENT).apply {
                        if (i > 0) marginStart = (5 * d).toInt()
                    })
            }
        }
        val on = ContextCompat.getColor(context, R.color.page_dash_on)
        val off = ContextCompat.getColor(context, R.color.page_dash_off)
        for (i in 0 until dashes.childCount) {
            dashes.getChildAt(i).background.mutate().setTint(if (i < filled) on else off)
        }
        val first = question < 0 && !award && !practice && page == 0
        prevButton.alpha = if (first) 0.45f else 1f
        nextButton.alpha = if (award) 0.45f else 1f
    }

    /** Fills the card for this page's thing to do or the question. */
    private fun fillCard(list: List<BookActivity>) {
        asking = false
        askText = ""
        stripThings?.removeAllViews()
        askAnswers?.removeAllViews()
        askBadge?.isVisible = false
        askLine?.isVisible = false
        askSmall?.isVisible = false
        if (list.isEmpty()) return
        val index = undone().firstOrNull() ?: list.lastIndex
        val activity = list[index]
        val key = key(index)
        askText = activity.prompt
        val great = context.getString(R.string.book_great)
        if (question >= 0 || activity.kind == BookActivity.PICK) {
            asking = true
            askTitle?.text = activity.prompt
            if (key in done) {
                showFeedback(great)
                return
            }
            val right = activity.answers.firstOrNull() ?: return
            activity.answers.shuffled().forEachIndexed { i, answer ->
                addOption(i, answer) { view ->
                    if (answer == right) complete(key, great) else wrong(view)
                }
            }
            return
        }
        stripPrompt?.text = activity.prompt
        if (key in done) {
            stripPrompt?.text = great
            return
        }
        when (activity.kind) {
            BookActivity.ACT -> addStripChip(context.getString(R.string.book_did_it_short)) { complete(key, great) }
            BookActivity.COLOUR -> addStripChip(context.getString(R.string.colour_time)) {
                player()?.pause()
                playColour(name) { complete(key, great) }
            }
            BookActivity.FIND -> {
                val all = (activity.answers + activity.picture).shuffled()
                stage.showTargets(all) { i, view ->
                    if (all[i] == activity.picture) {
                        stage.popTarget(view, gone = true)
                        complete(key, context.getString(R.string.book_found))
                    } else {
                        stage.popTarget(view, gone = false)
                        wrong(null)
                    }
                }
            }
            BookActivity.COUNT -> {
                // The things to count sit in the strip, as in the reference: tap each one
                var counted = 0
                repeat(activity.count.coerceIn(1, 8)) {
                    val thing = AppCompatTextView(context).apply {
                        text = activity.picture
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                        gravity = Gravity.CENTER
                        setPadding((2 * density()).toInt(), 0, (2 * density()).toInt(), 0)
                        isClickable = true
                        setOnClickListener { view ->
                            if (!view.isClickable) return@setOnClickListener
                            view.isClickable = false
                            counted++
                            view.animate().scaleX(1.4f).scaleY(1.4f).alpha(0.3f).setDuration(220).start()
                            clips.sound(ClipPlayer.POP)
                            clips.say(NUMBERS.getOrElse(counted - 1) { counted.toString() })
                            if (counted == activity.count.coerceIn(1, 8)) complete(key, context.getString(R.string.book_counted, counted))
                        }
                    }
                    stripThings?.addView(thing, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            }
        }
    }

    /** A quiz answer on the card: a soft row with its letter. */
    private fun addOption(index: Int, label: String, onTap: (View) -> Unit) {
        val list = askAnswers ?: return
        val d = density()
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_book_chip)
            minimumHeight = (32 * d).toInt()
            setPadding((8 * d).toInt(), (3 * d).toInt(), (10 * d).toInt(), (3 * d).toInt())
            isClickable = true
            isFocusable = true
            setOnClickListener { onTap(it) }
        }
        row.addView(AppCompatTextView(context).apply {
            text = ('A' + index).toString()
            gravity = Gravity.CENTER
            setBackgroundResource(R.drawable.bg_book_letter)
            setTextColor(ContextCompat.getColor(context, R.color.book_soft))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = storyFont()
        }, LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt()))
        row.addView(AppCompatTextView(context).apply {
            text = label
            setTextColor(ContextCompat.getColor(context, R.color.book_ink))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter_500)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = (10 * d).toInt() })
        list.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = (5 * d).toInt()
        })
    }

    /** A small yellow button in the strip, such as "I did it!". */
    private fun addStripChip(label: String, onTap: () -> Unit) {
        val d = density()
        stripThings?.addView(AppCompatTextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.play_on_sun))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = storyFont()
            maxLines = 1
            background = GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.play_sun))
                cornerRadius = 14 * d
            }
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            isClickable = true
            setOnClickListener { onTap() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (30 * d).toInt()).apply { marginStart = (6 * d).toInt() })
    }

    /** The end of the story on the card: the trophy, well done, the stars earned. */
    private fun awardCard() {
        val plan = plan ?: return
        asking = false
        askText = context.getString(R.string.book_award_heading)
        counter.setText(R.string.book_story_complete)
        stage.showPage(plan.pages.lastIndex, forward = true)
        comicBits("", plan.pages.lastIndex, context.getString(R.string.book_bubble_award))
        askAnswers?.removeAllViews()
        askBadge?.isVisible = true
        askTitle?.setText(R.string.book_award_heading)
        askLine?.text = if (stars == 1) context.getString(R.string.book_award_earned_one)
            else context.getString(R.string.book_award_earned, stars)
        askLine?.isVisible = true
        com.skd.dictionary.utils.KidRecord.best(context, "story_$name")?.let { best ->
            askSmall?.text = context.getString(R.string.score_best, best.best, best.outOf)
            askSmall?.isVisible = true
        } ?: run { askSmall?.isVisible = false }
        askBadge?.scaleX = 0.5f
        askBadge?.scaleY = 0.5f
        askBadge?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(500)
            ?.setInterpolator(android.view.animation.OvershootInterpolator(2f))?.start()
        arrange()
        clips.say(askText)
    }

    /** A comic page's extras: the speech bubble on the panel, the close look and its sound word. */
    private fun comicBits(pageWords: String, index: Int, line: String?) {
        if (!inCard) return
        val comic = settings.comicStory
        val said = line ?: bubbleLine(pageWords)
        bubble?.text = said.orEmpty()
        bubble?.isVisible = comic && !said.isNullOrBlank()
        if (!comic) return
        sound?.text = soundWord(pageWords, index)
        stage.post {
            val picture = stage.shownPicture ?: return@post
            // A close look at the lower left of the painting, where the story's things often are
            val size = (picture.height * 0.55f).toInt()
            val x = ((picture.width - size) * 0.62f).toInt().coerceAtLeast(0)
            val y = (picture.height * 0.4f).toInt().coerceAtMost(picture.height - 1)
            insetPicture?.setImageBitmap(android.graphics.Bitmap.createBitmap(picture, x, y, size, (picture.height - y).coerceAtMost(size)))
        }
    }

    /** A short thing a character says on this page, in quotes, for the speech bubble. */
    private fun bubbleLine(pageWords: String): String? {
        val found = Regex("[\"“]([^\"”]{2,48})[\"”]").find(pageWords)
        val said = found?.groupValues?.get(1)?.trim()
        if (said != null && said.split(' ').size <= 7) return said
        val lower = pageWords.lowercase()
        return BUBBLES.firstOrNull { lower.contains(it.first) }?.second
    }

    private fun soundWord(pageWords: String, index: Int): String {
        val lower = pageWords.lowercase()
        SOUNDS.firstOrNull { lower.contains(it.first) }?.let { return it.second }
        return OTHER_SOUNDS[index % OTHER_SOUNDS.size]
    }

    /** Re-draws what is on the card now, after the look changes. */
    private fun showAgain() {
        when {
            award -> awardCard()
            question >= 0 -> showQuestion(question)
            practice -> showPage(practicePages.getOrElse(practiceIndex) { page }, forward = true, turn = false, fromReading = true, practising = true)
            else -> showPage(page, forward = true, turn = false, fromReading = true)
        }
    }

    /** "Listen to the words": reads this page aloud. */
    private fun listen() {
        seekToPage()
        player()?.let { if (!it.isPlaying) it.play() }
    }

    private fun toggleBookmark() {
        if (marks.getInt(name, -1) == page) marks.edit().remove(name).apply()
        else {
            marks.edit().putInt(name, page).apply()
            clips.sound(ClipPlayer.CHIME)
        }
        markBookmark()
    }

    private fun markBookmark() {
        val kept = plan != null && marks.getInt(name, -1) == page && question < 0 && !award
        bookmark?.setImageResource(if (kept) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark)
    }

    /** The play button during a question ("Hear quiz") or at the end ("Read again"). */
    fun playPressed(): Boolean {
        if (!inCard || plan == null) return false
        return when {
            question >= 0 -> { sayPrompt(); true }
            award -> { readAgain(); true }
            else -> false
        }
    }

    /** The button beside play hears the question or the award again, in place of the next story. */
    fun skipPressed(): Boolean {
        if (!inCard || plan == null) return false
        if (question < 0 && !award) return false
        if (askText.isNotEmpty()) clips.say(askText)
        return true
    }

    /** Gives the play button and the one beside it their words and pictures for what is on the card. */
    fun relabel() {
        val icon = reader.findViewById<android.widget.ImageView>(R.id.ivReadPlay) ?: return
        val label = reader.findViewById<TextView>(R.id.tvReadPlay) ?: return
        val skip = reader.findViewById<android.widget.ImageButton>(R.id.btnReadNext) ?: return
        val special = inCard && plan != null && (question >= 0 || award)
        if (special) {
            if (skip.getTag(R.id.btnReadNext) == null) {
                skip.setTag(R.id.btnReadNext, true)
                skipShown = skip.visibility
            }
            icon.setImageResource(if (award) R.drawable.ic_book_open else R.drawable.ic_speaker_line)
            label.setText(if (award) R.string.book_read_again_short else R.string.book_hear_quiz)
            skip.setImageResource(R.drawable.ic_speaker_line)
            skip.visibility = View.VISIBLE
            return
        }
        if (skip.getTag(R.id.btnReadNext) != null) {
            skip.setTag(R.id.btnReadNext, null)
            skip.visibility = skipShown
        }
        skip.setImageResource(R.drawable.ic_skip_next)
        val playing = player()?.isPlaying == true
        icon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        label.setText(if (playing) R.string.read_pause else R.string.read_to_me)
    }

    private fun readAgain() {
        stars = 0
        done.clear()
        player()?.pause()
        player()?.seekToPart(0)
        showPage(0, forward = false)
    }

    fun release() {
        close()
        stopAmbient()
    }

    private fun density() = context.resources.displayMetrics.density

    private companion object {
        /** Height over width of the pictures (768 x 448). */
        const val PICTURE_SHAPE = 448f / 768f
        /** Letter sizes tried, largest first, until a page's words fit their panel; past the last they scroll. */
        // Starts a little bigger than before; every story on a phone ends up with the same size,
        // since all are measured against the longest pages of all the stories
        val WORD_SIZES = listOf(21f, 20f, 19f, 18f, 17f, 16f, 15f, 14f, 13f, 12f)
        const val LINE_GAP_DP = 5f
        /** The reference pages: the picture three wide by two high, 17 sp words on 27 dp lines (a comic's caption 15 on 23). */
        const val PAGE_SHAPE = 1.5f
        const val SHORTEST_SHAPE = 2.0f
        const val TRIMMED_SHAPE = 2.2f
        // The user's reference: 15 sp words on 24 dp lines
        const val BOOK_SP = 16f
        const val BOOK_LINE = 25f / 16f
        const val LAST_SHAPE = 3.2f
        const val COMIC_SP = 15f
        const val COMIC_LINE = 23f / 15f
        /** Room under the painting for a question with three answers, or the award. */
        const val UNDER_DP = 184f
        const val UNDER_TIGHT_DP = 170f
        const val INK = 0xFF141414.toInt()
        val SOUNDS = listOf(
            "plop" to "PLOP!", "splash" to "SPLASH!", "drink" to "SLURP!", "roar" to "ROAR!", "knock" to "KNOCK!",
            "crash" to "CRASH!", "bang" to "BANG!", "buzz" to "BUZZ!", "laugh" to "HA HA!", "cried" to "BOO HOO!",
            "idea" to "AHA!", "sleep" to "ZZZ...", "jump" to "BOING!", "ate " to "YUM!", "wolf" to "AWOO!",
            "think" to "HMM...", "thirsty" to "PHEW!", "found" to "AHA!", "ran " to "ZOOM!", "fell" to "THUD!",
        )
        val OTHER_SOUNDS = listOf("WOW!", "HMM...", "AHA!", "YAY!", "OOH!")
        /** What a character might say on a page about this, when the page has no words in quotes. */
        val BUBBLES = listOf(
            "thirsty" to "I'm so thirsty!", "hungry" to "I'm so hungry!", "idea" to "I have an idea!",
            "too low" to "I can't reach it!", "drank" to "Ahh! That's better!", "drink" to "Ahh! That's better!",
            "wolf" to "Wolf! Wolf!", "help" to "Help! Help!", "sorry" to "I'm sorry!", "thank" to "Thank you!",
            "laugh" to "Ha ha ha!", "cried" to "Boo hoo!", "sleep" to "Zzz...", "asleep" to "Zzz...",
            "happy" to "Hooray!", "won" to "I did it!", "found" to "Look what I found!", "saw" to "Look at that!",
            "ran" to "Run, run!", "race" to "Ready, go!", "gold" to "Gold! So shiny!", "friend" to "Let's be friends!",
            "share" to "Let's share!", "big" to "It's so big!", "sky" to "Look up high!", "knock" to "Knock knock!",
            "hello" to "Hello!",
        )
        private const val SHARED_SMALLEST = 15f

        /** The longest few pages of all the stories in the reading language, by length. */
        private val longest = HashMap<String, List<String>>()

        fun longestPages(context: Context): List<String> = longest.getOrPut(ReadLanguage.root) {
            val assets = context.assets
            val all = ArrayList<String>()
            for (file in assets.list(ReadLanguage.path("book")).orEmpty()) {
                try {
                    val plan = StoryBooks.parse(assets.open(ReadLanguage.path("book/$file")).bufferedReader().use { it.readText() })
                    val words = assets.open(ReadLanguage.path("story/$file")).bufferedReader().use { it.readText().trim() }
                    StoryBooks.pageRanges(plan, words).forEach { all += words.substring(it.first, it.last + 1) }
                } catch (e: Exception) {
                    // A story without its text in this language has no pages to measure
                }
            }
            all.sortedByDescending { it.length }.take(LONGEST_MEASURED)
        }

        private const val LONGEST_MEASURED = 4
        /** Upright screens shorter than this (in dp) give a page's activity the read-aloud buttons' room. */
        const val SHORT_DP = 720
        /** Screens shorter than this (in dp) lay a question's answers two to a row. */
        const val TIGHT_DP = 480
        const val ANSWER_ROW = "answer_row"

        /** How long a finished activity's cheer stays on a short screen. */
        const val DONE_PAUSE_MS = 1200L
        /** The background stays well under the voice, and drops lower still while it speaks. */
        const val AMBIENT_VOLUME = 0.10f
        const val AMBIENT_UNDER_VOICE = 0.04f
        const val AFTER_DONE_MS = 1300L
        val NUMBERS = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
    }
}
