package com.skd.dictionary.fragment

import androidx.appcompat.widget.AppCompatTextView
import android.animation.ObjectAnimator
import android.graphics.Typeface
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

    private var plan: StoryBookPlan? = null
    private var name = ""
    private var words = ""
    private var ranges: List<IntRange> = emptyList()

    /** The story's one letter size, kept as its pages turn. */
    private var storySize = 0f
    /** True while the words are fitted to the longest pages of all the stories, not only this one. */
    private var measureAll = true
    private var page = 0
    /** The end question being asked, or -1 while on the pages. */
    private var question = -1
    /**
     * The things to do come after the story, before the quiz, so every story page looks the same:
     * [practice] is true on one of them, showing again the page it belongs to.
     */
    private var practice = false
    private var practiceIndex = 0
    private val practicePages: List<Int>
        get() = plan?.pages?.indices?.filter { plan!!.pages[it].activities.isNotEmpty() }.orEmpty()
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
            stage.cover = textPanel
            // When the card changes size (a new screen, a page with or without something to do),
            // the words are fitted to it again
            frame.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) frame.post { fitWords() }
            }
            // The painting always sits under the words, never behind them
            val refit = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fitPicture() }
            textPanel.addOnLayoutChangeListener(refit)
            stage.addOnLayoutChangeListener(refit)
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
        styleSwitch?.isVisible = frame != null
        markStyle()
        stage.usePages(name, plan.pages.size)
        growStage(true)
        showPage(0, forward = true, turn = false)
        startAmbient(plan.sound)
    }

    fun close() {
        if (plan == null) return
        plan = null
        styleSwitch?.isVisible = false
        waiting = false
        bar.isVisible = false
        card.isVisible = false
        textPanel.isVisible = true
        controls.isVisible = true
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, WORD_SIZES.first())
        stage.clearTargets()
        growStage(false)
        stopAmbient()
    }

    /**
     * A story book's page keeps one size from the first page to the last, whatever each page has to
     * do: the picture and the words never shrink for an activity card, which sits under the page
     * in its own space and scrolls when it needs more room.
     */
    private fun fixPage(book: Boolean) {
        val sheet = frame ?: return
        val bottom = reader.findViewById<View>(R.id.readBottom) ?: return
        val pageParams = sheet.layoutParams as? LinearLayout.LayoutParams ?: return
        val bottomParams = bottom.layoutParams as? LinearLayout.LayoutParams ?: return
        if (!book) {
            pageParams.height = 0
            pageParams.weight = 1f
            bottomParams.height = ViewGroup.LayoutParams.WRAP_CONTENT
            bottomParams.weight = 0f
            sheet.layoutParams = pageParams
            bottom.layoutParams = bottomParams
            return
        }
        reader.post {
            if (plan == null) return@post
            val above = sheet.top - reader.paddingTop
            val room = reader.height - reader.paddingTop - reader.paddingBottom - above
            if (room <= 0) return@post
            // Room under the page for the page bar and the reading buttons (the things to do come
            // after the story, and scroll there if they need more); the page keeps most of the screen
            val under = (bottomNeeded() + 8 * density()).toInt()
            val height = (room - under).coerceIn((room * 0.55f).toInt(), (room * 0.84f).toInt())
            pageParams.height = height
            pageParams.weight = 0f
            bottomParams.height = 0
            bottomParams.weight = 1f
            sheet.layoutParams = pageParams
            bottom.layoutParams = bottomParams
        }
    }

    /** How tall the page bar and the reading buttons under the page are. */
    private fun bottomNeeded(): Int {
        fun tall(v: View): Int {
            if (v.height > 0) return v.height + ((v.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0)
            v.measure(View.MeasureSpec.makeMeasureSpec(reader.width, View.MeasureSpec.AT_MOST), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            return v.measuredHeight + ((v.layoutParams as? ViewGroup.MarginLayoutParams)?.let { it.topMargin + it.bottomMargin } ?: 0)
        }
        return tall(bar) + tall(controls)
    }

    /** The picture is the heart of a book page, so the stage grows to show it whole. */
    private fun growStage(book: Boolean) {
        // In its framed card the picture fills the card: the card itself keeps one size
        if (frame != null) {
            fixPage(book)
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
        highlight = null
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
            fitWords()
            fitPicture()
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
        // Story pages have nothing to do: that comes after the story
        if (!practice) return emptyList()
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
            text.text = page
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
            practice -> plan.pages[page].activities
            else -> emptyList()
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
        feedback.text = message
        feedback.isVisible = true
    }

    private fun showStars(bounce: Boolean = false) {
        starsView.text = context.getString(R.string.book_stars, stars)
        if (bounce) {
            starsView.animate().scaleX(1.5f).scaleY(1.5f).setDuration(160).withEndAction {
                starsView.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
            }.start()
        }
    }

    /** The reading waits here: the card bounces and says what to do. */
    private fun nudge() {
        card.animate().translationY(-10 * density()).setDuration(160).withEndAction {
            card.animate().translationY(0f).setDuration(220).start()
        }.start()
        sayPrompt()
    }

    private fun sayPrompt() {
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
