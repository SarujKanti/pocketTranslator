package com.skd.dictionary.view

import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.Spannable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ClickableSpan
import android.text.style.ReplacementSpan
import android.view.View
import android.widget.ImageButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import com.skd.dictionary.R
import com.skd.dictionary.utils.PoemTheme
import kotlin.math.roundToInt

/**
 * How an opened poem looks: back, title and heart on top, the picture, the words on a card in the
 * poem's colours, and Read Along, previous, play, next and Repeat below. It only shows things;
 * what the buttons do is decided by whoever owns it.
 */
class PoemScreen(val root: View) {

    private val context = root.context
    private val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    private val density = context.resources.displayMetrics.density

    val back: ImageButton = root.findViewById(R.id.btnPoemBack)
    val heart: ImageButton = root.findViewById(R.id.btnPoemHeart)
    val colour: ImageButton = root.findViewById(R.id.btnPoemColour)
    val stage: StoryStageView = root.findViewById(R.id.poemStage)
    val readAlong: MaterialButton = root.findViewById(R.id.btnReadAlong)
    val previous: ImageButton = root.findViewById(R.id.btnPoemPrev)
    val play: ImageButton = root.findViewById(R.id.btnPoemPlay)
    val next: ImageButton = root.findViewById(R.id.btnPoemNext)
    val repeat: MaterialButton = root.findViewById(R.id.btnPoemRepeat)

    private val title: TextView = root.findViewById(R.id.tvPoemTitle)
    private val scroll: ScrollView = root.findViewById(R.id.poemScroll)
    private val scene: PoemSceneView = root.findViewById(R.id.poemScene)
    val text: TextView = root.findViewById(R.id.tvPoemText)

    private var main = 0
    private var fill = 0

    private var words = SpannableString("")
    private var keywords = mapOf<IntRange, ChipSpan>()
    private var line: Any? = null
    private var sung: IntRange? = null
    private var sungChip: ChipSpan? = null

    init {
        text.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            val layout = text.layout ?: return@addOnLayoutChangeListener
            val margin = (0 until layout.lineCount).minOfOrNull { text.totalPaddingLeft + layout.getLineLeft(it) }
            scene.roomForStars = margin == null || margin >= STAR_ROOM_DP * density
        }
        // On a narrow phone, or beside the picture, the two named buttons put the icon on top.
        val configuration = context.resources.configuration
        val sideways = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        if (sideways || configuration.screenWidthDp < WIDE_DP) {
            listOf(readAlong, repeat).forEach {
                it.iconGravity = MaterialButton.ICON_GRAVITY_TOP
                it.iconPadding = 0
                it.textSize = 11f
            }
        }
        // The picture keeps near its own shape: upright it is as tall as that makes it, up to a
        // limit; sideways it takes no more than the height beside the words.
        stage.addOnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
            val most = if (sideways) (view.parent as View).height
            else context.resources.getDimensionPixelSize(R.dimen.poem_picture_max)
            val tall = minOf((right - left) * 9 / 16, most)
            if (tall > 0 && view.layoutParams.height != tall) {
                view.post { view.layoutParams = view.layoutParams.apply { height = tall } }
            }
        }
    }

    /**
     * Shows [poem] under its [heading] in [theme]'s colours; a tap on a line calls [onLine] with
     * where that line starts.
     */
    fun show(heading: String, poem: String, theme: PoemTheme, onLine: (Int) -> Unit) {
        applyColours(theme)
        title.text = heading

        words = SpannableString(poem)
        var start = 0
        poem.split('\n').forEach { row ->
            if (row.isNotBlank()) {
                val from = start + row.indexOfFirst { !it.isWhitespace() }
                words.setSpan(object : ClickableSpan() {
                    override fun onClick(widget: View) = onLine(from)
                    // A line looks like any other text, not like a link.
                    override fun updateDrawState(ds: TextPaint) = Unit
                }, from, start + row.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            start += row.length + 1
        }
        keywords = PoemTheme.places(poem, theme.keywords).mapIndexed { index, place ->
            val colour = CHIPS[index % CHIPS.size]
            place to ChipSpan(ColorUtils.setAlphaComponent(colour, if (dark) 0x55 else 0x99), main)
        }.toMap()
        line = null
        sung = null
        sungChip = null
        keywords.forEach { (place, chip) -> mark(words, chip, place) }

        text.setText(words, TextView.BufferType.SPANNABLE)
        text.movementMethod = LinkMovementMethod.getInstance()
        text.highlightColor = 0
        scroll.scrollTo(0, 0)
        root.isVisible = true
    }

    fun hide() {
        root.isVisible = false
    }

    /** Puts a soft patch behind the line from [from] to [to], or takes it away when [to] is 0. */
    fun showLine(from: Int, to: Int) {
        val shown = text.text as? Spannable ?: return
        line?.let { shown.removeSpan(it) }
        line = null
        if (to <= from || to > shown.length) return
        line = BackgroundColorSpan(ColorUtils.setAlphaComponent(main, if (dark) 0x40 else 0x22)).also {
            shown.setSpan(it, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        bringIntoView(from, to)
    }

    /** Fills in the word at [place], the one being said or sung; null fills in none. */
    fun showWord(place: IntRange?) {
        if (place == sung) return
        val shown = text.text as? Spannable ?: return
        sungChip?.let { shown.removeSpan(it) }
        sung?.let { old -> keywords[old]?.let { mark(shown, it, old) } }
        sung = null
        sungChip = null
        if (place == null || place.last >= shown.length) return
        keywords[place]?.let { shown.removeSpan(it) }
        sung = place
        sungChip = ChipSpan(fill, WHITE).also { mark(shown, it, place) }
    }

    /** Play shows Pause while the poem is sung; Read Along is filled in while it is read. */
    fun showButtons(singing: Boolean, reading: Boolean, repeating: Boolean) {
        play.setImageResource(if (singing) R.drawable.ic_pause else R.drawable.ic_play)
        play.contentDescription = context.getString(if (singing) R.string.poem_pause else R.string.poem_play)
        val surface = ContextCompat.getColor(context, R.color.surface)
        listOf(readAlong to reading, repeat to repeating).forEach { (button, on) ->
            button.isSelected = on
            val ink = if (on) WHITE else main
            button.backgroundTintList = ColorStateList.valueOf(if (on) fill else surface)
            button.strokeColor = ColorStateList.valueOf(ColorUtils.blendARGB(surface, main, 0.3f))
            button.setTextColor(ink)
            button.iconTint = ColorStateList.valueOf(ink)
        }
    }

    /** An arrow with nowhere to go is faded and cannot be tapped. */
    fun showArrows(hasPrevious: Boolean, hasNext: Boolean) {
        listOf(previous to hasPrevious, next to hasNext).forEach { (button, on) ->
            button.isEnabled = on
            button.isClickable = on
            button.alpha = if (on) 1f else 0.3f
        }
    }

    fun showHeart(liked: Boolean) {
        heart.setImageResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart)
        heart.imageTintList = ColorStateList.valueOf(if (liked) HEART else main)
        heart.contentDescription =
            context.getString(if (liked) R.string.poem_unfavourite else R.string.poem_favourite)
    }

    private fun applyColours(theme: PoemTheme) {
        val surface = ContextCompat.getColor(context, R.color.surface)
        val page = ContextCompat.getColor(context, R.color.bg_learn)
        fill = theme.main
        // The poem's colour is deep; on a dark screen it is lightened so it can be read.
        main = if (dark) ColorUtils.blendARGB(theme.main, WHITE, 0.6f) else theme.main

        // Rounding can leave a blend a shade see-through, and the list behind would show.
        val paper = ColorUtils.blendARGB(page, main, if (dark) 0.08f else 0.04f)
        root.setBackgroundColor(ColorUtils.setAlphaComponent(paper, 255))
        val soft = ColorUtils.blendARGB(surface, main, if (dark) 0.14f else 0.05f)
        val edge = ColorUtils.blendARGB(surface, main, 0.22f)
        scroll.background = rounded(soft, edge, 20f)
        scroll.clipToOutline = true

        title.setTextColor(main)
        text.setTextColor(main)
        scene.show(theme.copy(main = main), dark)
        listOf(back, heart, previous, next).forEach {
            it.background = rounded(surface, edge, 40f)
            it.imageTintList = ColorStateList.valueOf(main)
        }
        play.background = rounded(fill, fill, 40f)
        // The palette keeps its own paint colours
        colour.background = rounded(surface, edge, 40f)
    }

    private fun mark(on: Spannable, chip: ChipSpan, place: IntRange) =
        on.setSpan(chip, place.first, place.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    /** Scrolls so that the line being said can be seen. */
    private fun bringIntoView(from: Int, to: Int) {
        val layout = text.layout ?: return
        val area = Rect(
            0,
            text.totalPaddingTop + layout.getLineTop(layout.getLineForOffset(from)),
            text.width,
            text.totalPaddingTop + layout.getLineBottom(layout.getLineForOffset(to - 1))
        )
        text.requestRectangleOnScreen(area)
    }

    private fun rounded(colour: Int, edge: Int, radius: Float) = GradientDrawable().apply {
        setColor(colour)
        setStroke(density.roundToInt(), edge)
        cornerRadius = radius * density
    }

    /** A word on a rounded patch of colour that does not move the words around it. */
    private inner class ChipSpan(private val patch: Int, private val ink: Int) : ReplacementSpan() {

        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            if (fm != null) paint.getFontMetricsInt(fm)
            return paint.measureText(text, start, end).roundToInt()
        }

        override fun draw(
            canvas: Canvas, text: CharSequence, start: Int, end: Int,
            x: Float, top: Int, y: Int, bottom: Int, paint: Paint
        ) {
            val old = paint.color
            paint.color = patch
            canvas.drawRoundRect(
                x - 3 * density, y + paint.ascent() - density,
                x + paint.measureText(text, start, end) + 3 * density, y + paint.descent() + density,
                8 * density, 8 * density, paint
            )
            paint.color = ink
            canvas.drawText(text, start, end, x, y.toFloat(), paint)
            paint.color = old
        }
    }

    private companion object {
        const val WIDE_DP = 480
        /** The space beside the longest line that the stars need. */
        const val STAR_ROOM_DP = 46
        const val WHITE = 0xFFFFFFFF.toInt()
        const val HEART = 0xFFE5446D.toInt()
        /** Amber, sky and lilac, for the picked-out words. */
        val CHIPS = intArrayOf(0xFFFFC93C.toInt(), 0xFF7FDBF5.toInt(), 0xFFC9A6FF.toInt())
    }
}
