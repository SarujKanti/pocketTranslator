package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.skd.dictionary.utils.PoemTheme
import com.skd.dictionary.utils.Scene
import kotlin.math.cos
import kotlin.math.sin

/** The little scene behind a poem's words: stars at the sides and hills along the bottom. */
class PoemSceneView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {

    private var theme = PoemTheme.of("", "")
    private var night = false
    /** False when the words reach so far to the sides that stars would sit on them. */
    var roomForStars = true
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val unit = resources.displayMetrics.density

    fun show(newTheme: PoemTheme, dark: Boolean) {
        theme = newTheme
        night = dark
        invalidate()
    }

    /** Takes the size of the card it is behind, and never makes the card bigger. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val back = shade(if (night) 0.22f else 0.16f)
        val front = shade(if (night) 0.34f else 0.28f)
        val detail = shade(if (night) 0.75f else 0.55f)

        // Twinkles down the two sides; a narrow card or long lines leave no room for them
        if (roomForStars && w >= STARS_FROM_DP * unit) {
            paint.color = if (night) 0x99FFC93C.toInt() else 0xFFFFC93C.toInt()
            star(canvas, 26 * unit, 34 * unit, 8 * unit)
            star(canvas, 16 * unit, 82 * unit, 5 * unit)
            star(canvas, w - 24 * unit, 48 * unit, 9 * unit)
            star(canvas, w - 40 * unit, 104 * unit, 4 * unit)
        }

        hill(canvas, back, h - 38 * unit, 0.3f, w, h)
        hill(canvas, front, h - 20 * unit, 0.72f, w, h)

        when (theme.scene) {
            Scene.NIGHT -> {
                pine(canvas, 22 * unit, h - 14 * unit, 46 * unit, detail)
                pine(canvas, 44 * unit, h - 8 * unit, 32 * unit, detail)
                house(canvas, 68 * unit, h - 8 * unit, detail)
                pine(canvas, w - 26 * unit, h - 12 * unit, 42 * unit, detail)
                telescope(canvas, w - 68 * unit, h - 8 * unit, detail)
            }
            Scene.MEADOW -> {
                pine(canvas, 24 * unit, h - 12 * unit, 40 * unit, detail)
                pine(canvas, w - 24 * unit, h - 14 * unit, 46 * unit, detail)
                flower(canvas, 56 * unit, h - 16 * unit, 0xFFFF8FB1.toInt())
                flower(canvas, 82 * unit, h - 8 * unit, 0xFFFFC93C.toInt())
                flower(canvas, w - 62 * unit, h - 12 * unit, 0xFF9C8CFF.toInt())
                flower(canvas, w - 92 * unit, h - 6 * unit, 0xFFFF8FB1.toInt())
            }
            Scene.RAIN -> {
                paint.color = detail
                listOf(30f to 62f, 52f to 44f, 76f to 58f, 100f to 40f).forEach { (x, up) ->
                    drop(canvas, x * unit, h - up * unit)
                    drop(canvas, w - x * unit, h - (up - 8f) * unit)
                }
                flower(canvas, 42 * unit, h - 12 * unit, 0xFFFF8FB1.toInt())
                flower(canvas, w - 48 * unit, h - 12 * unit, 0xFFFFC93C.toInt())
            }
            Scene.ROOM -> {
                block(canvas, 14 * unit, h - 8 * unit, 24 * unit, 0xFFFF9F68.toInt())
                block(canvas, 40 * unit, h - 8 * unit, 18 * unit, 0xFF6FC3FF.toInt())
                block(canvas, 20 * unit, h - 33 * unit, 18 * unit, 0xFFFFC93C.toInt())
                block(canvas, w - 42 * unit, h - 8 * unit, 26 * unit, 0xFF8FD18A.toInt())
                block(canvas, w - 66 * unit, h - 8 * unit, 18 * unit, 0xFFFF8FB1.toInt())
            }
        }
    }

    private fun shade(amount: Float) = ColorUtils.setAlphaComponent(theme.main, (amount * 255).toInt())

    private fun star(canvas: Canvas, x: Float, y: Float, radius: Float) {
        path.reset()
        repeat(10) {
            val angle = Math.PI / 5 * it - Math.PI / 2
            val reach = if (it % 2 == 0) radius else radius * 0.48f
            val px = x + reach * cos(angle).toFloat()
            val py = y + reach * sin(angle).toFloat()
            if (it == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun hill(canvas: Canvas, color: Int, top: Float, crest: Float, w: Float, h: Float) {
        paint.color = color
        path.reset()
        path.moveTo(0f, top + 14 * unit)
        path.quadTo(w * crest, top - 22 * unit, w, top + 10 * unit)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun pine(canvas: Canvas, x: Float, ground: Float, tall: Float, color: Int) {
        paint.color = color
        repeat(3) {
            val top = ground - tall + tall * 0.24f * it
            val half = tall * (0.18f + 0.06f * it)
            path.reset()
            path.moveTo(x, top)
            path.lineTo(x + half, top + tall * 0.42f)
            path.lineTo(x - half, top + tall * 0.42f)
            path.close()
            canvas.drawPath(path, paint)
        }
        canvas.drawRect(x - 2 * unit, ground - tall * 0.12f, x + 2 * unit, ground, paint)
    }

    private fun house(canvas: Canvas, x: Float, ground: Float, color: Int) {
        paint.color = color
        canvas.drawRect(x, ground - 16 * unit, x + 26 * unit, ground, paint)
        path.reset()
        path.moveTo(x - 4 * unit, ground - 15 * unit)
        path.lineTo(x + 13 * unit, ground - 28 * unit)
        path.lineTo(x + 30 * unit, ground - 15 * unit)
        path.close()
        canvas.drawPath(path, paint)
        paint.color = 0xFFFFD66B.toInt()
        canvas.drawRect(x + 9 * unit, ground - 11 * unit, x + 17 * unit, ground - 4 * unit, paint)
    }

    private fun telescope(canvas: Canvas, x: Float, ground: Float, color: Int) {
        paint.color = color
        paint.strokeWidth = 2 * unit
        canvas.drawLine(x, ground - 20 * unit, x - 9 * unit, ground, paint)
        canvas.drawLine(x, ground - 20 * unit, x + 9 * unit, ground, paint)
        canvas.drawLine(x, ground - 20 * unit, x, ground, paint)
        paint.strokeWidth = 7 * unit
        canvas.drawLine(x - 12 * unit, ground - 17 * unit, x + 14 * unit, ground - 30 * unit, paint)
    }

    private fun flower(canvas: Canvas, x: Float, y: Float, color: Int) {
        paint.color = color
        repeat(5) {
            val angle = Math.PI * 2 / 5 * it - Math.PI / 2
            canvas.drawCircle(x + 5 * unit * cos(angle).toFloat(), y + 5 * unit * sin(angle).toFloat(), 4 * unit, paint)
        }
        paint.color = 0xFFFFF1C4.toInt()
        canvas.drawCircle(x, y, 3 * unit, paint)
    }

    private fun drop(canvas: Canvas, x: Float, y: Float) {
        path.reset()
        path.moveTo(x, y - 9 * unit)
        path.quadTo(x + 6 * unit, y, x, y + 3 * unit)
        path.quadTo(x - 6 * unit, y, x, y - 9 * unit)
        path.close()
        canvas.drawPath(path, paint)
    }

    private fun block(canvas: Canvas, x: Float, ground: Float, size: Float, color: Int) {
        paint.color = color
        canvas.drawRoundRect(x, ground - size, x + size, ground, 4 * unit, 4 * unit, paint)
        paint.color = 0x66FFFFFF
        canvas.drawCircle(x + size / 2, ground - size / 2, size / 5, paint)
    }

    private companion object {
        const val STARS_FROM_DP = 340
    }
}
