package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.ContextCompat
import com.skd.dictionary.R
import com.skd.dictionary.utils.Letter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * A winding path of stepping stones, one for each letter, zig-zagging down the screen.
 * A stone shows the letter, a word for it and a star once the letter has been finished.
 * Meant to sit in a ScrollView.
 */
class LetterMapView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onLetterClick: ((Int) -> Unit)? = null

    private var letters: List<Letter> = emptyList()
    private var finished: Set<String> = emptySet()
    private var selected = -1
    private var locale: Locale = Locale.US

    private val density = resources.displayMetrics.density
    private val stoneWidth = 160f * density
    private val stoneHeight = 80f * density
    private val gap = 112f * density
    private val top = 48f * density

    private val stones = listOf(
        Stone(R.color.play_sun, R.color.play_sun_lip, R.color.play_on_sun, R.color.play_tangerine),
        Stone(R.color.play_blue, R.color.play_blue_lip, R.color.white, R.color.play_blue),
        Stone(R.color.play_tangerine, R.color.play_tangerine_lip, R.color.white, R.color.play_tangerine),
        Stone(R.color.play_grape, R.color.play_grape_lip, R.color.white, R.color.play_grape)
    )

    private class Stone(val fill: Int, val lip: Int, val ink: Int, val letter: Int)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val trail = Path()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f

    /** Shows [newLetters]; [done] are the glyphs already finished and [current] the selected index. */
    fun show(newLetters: List<Letter>, done: Set<String>, current: Int, newLocale: Locale) {
        letters = newLetters
        finished = done
        selected = current
        locale = newLocale
        requestLayout()
        invalidate()
    }

    /** Where the middle of stone [index] is, from the top of the view. */
    fun centerY(index: Int) = top + index * gap

    private fun left(index: Int): Float {
        val side = width * 0.05f
        return if (index % 2 == 0) side else width - stoneWidth - side
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = (top + letters.size * gap + 40f * density).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (letters.isEmpty()) return

        // The dotted trail joining the stones.
        trail.reset()
        letters.indices.forEach { i ->
            val x = left(i) + stoneWidth / 2f
            val y = centerY(i)
            if (i == 0) trail.moveTo(x, y) else {
                val px = left(i - 1) + stoneWidth / 2f
                val middle = (centerY(i - 1) + y) / 2f
                trail.cubicTo(px, middle, x, middle, x, y)
            }
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 9f * density
        paint.color = ContextCompat.getColor(context, R.color.play_map_trail)
        paint.pathEffect = DashPathEffect(floatArrayOf(18f * density, 14f * density), 0f)
        canvas.drawPath(trail, paint)
        paint.pathEffect = null

        letters.forEachIndexed { i, letter -> drawStone(canvas, i, letter) }
    }

    private fun drawStone(canvas: Canvas, index: Int, letter: Letter) {
        val stone = stones[index % stones.size]
        val x = left(index)
        val y = centerY(index) - stoneHeight / 2f
        val radius = stoneHeight / 2f
        val lip = 5f * density

        paint.style = Paint.Style.FILL
        paint.color = ContextCompat.getColor(context, stone.lip)
        rect.set(x, y + lip, x + stoneWidth, y + stoneHeight + lip)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.color = ContextCompat.getColor(context, stone.fill)
        rect.set(x, y, x + stoneWidth, y + stoneHeight)
        canvas.drawRoundRect(rect, radius, radius, paint)
        if (index == selected) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f * density
            paint.color = ContextCompat.getColor(context, R.color.text_primary)
            rect.inset(-3f * density, -3f * density)
            canvas.drawRoundRect(rect, radius + 3f * density, radius + 3f * density, paint)
        }

        // The coin with the letter.
        val coin = 29f * density
        val cx = x + 10f * density + coin
        val cy = y + stoneHeight / 2f
        paint.style = Paint.Style.FILL
        paint.color = ContextCompat.getColor(context, R.color.white)
        canvas.drawCircle(cx, cy, coin, paint)
        drawFitted(canvas, letter.glyph, cx, cy, coin * 1.45f, 28f * density, stone.letter, true)

        // A word for it, and whether it has been played.
        val textLeft = cx + coin + 10f * density
        val room = x + stoneWidth - 12f * density - textLeft
        val label = letter.examples.firstOrNull()?.word ?: letter.reading.takeIf { it != letter.glyph }.orEmpty()
        val ink = stone.ink
        if (label.isNotEmpty()) {
            drawFitted(canvas, label, textLeft, cy - 4f * density, room, 17f * density, ink, false)
        }
        val state = context.getString(
            if (letter.glyph in finished) R.string.star_done else R.string.stone_play
        )
        drawFitted(canvas, state, textLeft, cy + 18f * density, room, 13f * density, ink, false)
    }

    /** Draws [text] as large as [size] allows without being wider than [room]. */
    private fun drawFitted(
        canvas: Canvas, text: String, x: Float, y: Float, room: Float, size: Float,
        colorRes: Int, centred: Boolean
    ) {
        paint.style = Paint.Style.FILL
        paint.color = ContextCompat.getColor(context, colorRes)
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textLocale = if (centred) locale else Locale.getDefault()
        paint.textAlign = if (centred) Paint.Align.CENTER else Paint.Align.LEFT
        paint.textSize = size
        val width = paint.measureText(text)
        if (width > room) paint.textSize = size * room / width
        // Centre on the line y by the middle of the letters rather than their baseline.
        val metrics = paint.fontMetrics
        val baseline = y - (metrics.ascent + metrics.descent) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_UP -> if (abs(event.x - downX) < touchSlop && abs(event.y - downY) < touchSlop) {
                val index = indexAt(event.x, event.y)
                if (index >= 0) {
                    performClick()
                    onLetterClick?.invoke(index)
                }
            }
        }
        return true
    }

    private fun indexAt(x: Float, y: Float): Int = letters.indices.firstOrNull { i ->
        x in left(i)..(left(i) + stoneWidth) && abs(y - centerY(i)) <= min(stoneHeight, gap) / 2f
    } ?: -1

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
