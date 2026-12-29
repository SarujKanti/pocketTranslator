package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import com.skd.dictionary.fragment.HomePlace

/**
 * The drawing inside a Home card: hills along the foot, sparkles, and a few things that belong to
 * the subject (letters, numbers, clouds, notes, little pictures, balloons,
 * question marks, paint). All of it is
 * drawn over the card's own colours, away from the words and the picture circle.
 */
class HomeCardArt @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var place = HomePlace.ENGLISH
        set(value) {
            field = value
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val cut = Path()
    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0 || h <= 0) return

        // Two hills along the foot; the half circle at the top is water, drawn by WaveView
        hill(canvas, w, h, h - 62 * dp, 26 * dp, white(0x1C))
        hill(canvas, w, h, h - 40 * dp, -20 * dp, white(0x17))

        when (place) {
            HomePlace.ENGLISH -> glyphs(canvas, "A" to spot(22, 40, 34, -14), "B" to spot(52, 62, 24, 12), "C" to spot(22, 82, 21, -8))
            HomePlace.NUMBERS -> glyphs(canvas, "π" to spot(22, 38, 36, -12), "√" to spot(52, 62, 28, 10), "7" to spot(22, 84, 22, -8))
            HomePlace.WORDS -> {
                bubble(canvas, 10f, 16f, "sun", -8f)
                bubble(canvas, 26f, 52f, "dog", 8f)
            }
            HomePlace.STORIES -> {
                cloud(canvas, 30f, 28f, 1f)
                cloud(canvas, 50f, 66f, 0.7f)
            }
            HomePlace.RHYMES -> glyphs(canvas, "♪" to spot(20, 40, 36, -14), "♫" to spot(50, 62, 30, 10), "♪" to spot(20, 84, 23, 12))
            HomePlace.CHARTS -> {
                snapshot(canvas, 12f, 16f, -10f, 0xFFFF6B8B.toInt())
                snapshot(canvas, 40f, 42f, 8f, 0xFF5BC8F5.toInt())
                snapshot(canvas, 10f, 58f, -4f, 0xFF8CE07A.toInt())
            }
            HomePlace.PLAY -> {
                balloon(canvas, 24f, 28f, 12f, 0xFFFF6B8B.toInt())
                balloon(canvas, 52f, 44f, 10f, 0xFF5BC8F5.toInt())
                balloon(canvas, 24f, 62f, 8f, 0xFF8CE07A.toInt())
            }
            HomePlace.QUIZ -> glyphs(canvas, "?" to spot(20, 40, 38, -16), "?" to spot(50, 62, 27, 14), "?" to spot(24, 84, 19, -6))
            HomePlace.COLOURING -> {
                blob(canvas, 22f, 26f, 11f, 0xFFFFE27A.toInt())
                blob(canvas, 50f, 44f, 8f, 0xFF7CF0C8.toInt())
                blob(canvas, 24f, 62f, 9f, 0xFFFF9EC4.toInt())
                blob(canvas, 52f, 74f, 6f, 0xFF8FD3FF.toInt())
            }
            HomePlace.LANGUAGES -> glyphs(canvas, "అ" to spot(22, 38, 30, -12), "क" to spot(52, 62, 25, 12), "அ" to spot(24, 84, 21, -8))
        }

        sparkle(canvas, 60 * dp, 18 * dp, 6 * dp, white(0xD0))
        sparkle(canvas, 10 * dp, 62 * dp, 3.5f * dp, white(0xA0))
        sparkle(canvas, w - 16 * dp, h - 58 * dp, 5 * dp, white(0xB0))

        // A darker lip along the bottom, so the card looks like a button that can be pressed
        val radius = 26 * dp
        path.reset()
        box.set(0f, 0f, w, h)
        path.addRoundRect(box, radius, radius, Path.Direction.CW)
        cut.reset()
        box.set(0f, -6 * dp, w, h - 6 * dp)
        cut.addRoundRect(box, radius, radius, Path.Direction.CW)
        path.op(cut, Path.Op.DIFFERENCE)
        fill(0x33000000)
        canvas.drawPath(path, paint)

        // A thin bright rim
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * dp
        paint.color = white(0x40)
        box.set(dp, dp, w - dp, h - dp)
        canvas.drawRoundRect(box, radius, radius, paint)
    }

    private fun white(alpha: Int) = (alpha shl 24) or 0xFFFFFF

    private fun fill(color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
    }

    /** A wave from side to side at [top], bulging by [rise], filled down to the foot. */
    private fun hill(canvas: Canvas, w: Float, h: Float, top: Float, rise: Float, color: Int) {
        path.reset()
        path.moveTo(0f, top)
        path.cubicTo(w * 0.3f, top - rise, w * 0.65f, top + rise, w, top - rise * 0.4f)
        path.lineTo(w, h)
        path.lineTo(0f, h)
        path.close()
        fill(color)
        canvas.drawPath(path, paint)
    }

    /** Where a character goes, in dp: its middle, its size and its lean. */
    private data class Spot(val x: Int, val y: Int, val size: Int, val turn: Int)

    private fun spot(x: Int, y: Int, size: Int, turn: Int) = Spot(x, y, size, turn)

    private fun glyphs(canvas: Canvas, vararg marks: Pair<String, Spot>) {
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        marks.forEachIndexed { index, (text, at) ->
            fill(white(0x8C - index * 0x14))
            paint.textSize = at.size * dp
            canvas.save()
            canvas.rotate(at.turn.toFloat(), at.x * dp, at.y * dp)
            canvas.drawText(text, at.x * dp, at.y * dp - (paint.ascent() + paint.descent()) / 2, paint)
            canvas.restore()
        }
        paint.typeface = null
    }

    /** A word being said: a speech bubble with its tail at the lower left. */
    private fun bubble(canvas: Canvas, x: Float, y: Float, word: String, turn: Float) {
        val width = 46f
        val height = 26f
        canvas.save()
        canvas.rotate(turn, (x + width / 2) * dp, (y + height / 2) * dp)
        path.reset()
        box.set(x * dp, y * dp, (x + width) * dp, (y + height) * dp)
        path.addRoundRect(box, 11 * dp, 11 * dp, Path.Direction.CW)
        cut.reset()
        cut.moveTo((x + 8) * dp, (y + height - 4) * dp)
        cut.lineTo((x + 6) * dp, (y + height + 8) * dp)
        cut.lineTo((x + 19) * dp, (y + height - 4) * dp)
        cut.close()
        path.op(cut, Path.Op.UNION)
        fill(white(0x8C))
        canvas.drawPath(path, paint)
        fill(0x66000000)
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 14 * dp
        canvas.drawText(word, (x + width / 2) * dp, (y + height / 2) * dp - (paint.ascent() + paint.descent()) / 2, paint)
        paint.typeface = null
        canvas.restore()
    }

    /** A little picture card, as pinned on a chart. */
    private fun snapshot(canvas: Canvas, x: Float, y: Float, turn: Float, color: Int) {
        canvas.save()
        canvas.rotate(turn, (x + 13) * dp, (y + 15) * dp)
        fill(white(0xC0))
        box.set(x * dp, y * dp, (x + 26) * dp, (y + 30) * dp)
        canvas.drawRoundRect(box, 6 * dp, 6 * dp, paint)
        fill(color)
        canvas.drawCircle((x + 13) * dp, (y + 12) * dp, 7 * dp, paint)
        fill(0x40000000)
        box.set((x + 6) * dp, (y + 22) * dp, (x + 20) * dp, (y + 25) * dp)
        canvas.drawRoundRect(box, 2 * dp, 2 * dp, paint)
        canvas.restore()
    }

    private fun cloud(canvas: Canvas, x: Float, y: Float, size: Float) {
        val s = size * dp
        // One shape, so the see-through circles don't show where they overlap
        path.reset()
        path.addCircle(x * dp - 11 * s, y * dp + 3 * s, 9 * s, Path.Direction.CW)
        path.addCircle(x * dp, y * dp - 3 * s, 13 * s, Path.Direction.CW)
        path.addCircle(x * dp + 13 * s, y * dp + 3 * s, 9 * s, Path.Direction.CW)
        box.set(x * dp - 11 * s, y * dp + 2 * s, x * dp + 13 * s, y * dp + 12 * s)
        path.addRect(box, Path.Direction.CW)
        fill(white(0x73))
        canvas.drawPath(path, paint)
    }

    private fun balloon(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * dp
        paint.color = white(0xB0)
        path.reset()
        path.moveTo(x * dp, (y + r * 1.2f) * dp)
        path.quadTo((x + 5) * dp, (y + r * 1.7f) * dp, (x - 1) * dp, (y + r * 2.3f) * dp)
        canvas.drawPath(path, paint)
        fill(color)
        box.set((x - r) * dp, (y - r * 1.2f) * dp, (x + r) * dp, (y + r * 1.2f) * dp)
        canvas.drawOval(box, paint)
        // The shine
        fill(white(0x99))
        canvas.drawCircle((x - r * 0.35f) * dp, (y - r * 0.5f) * dp, r * 0.22f * dp, paint)
    }

    private fun blob(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        fill(color)
        canvas.drawCircle(x * dp, y * dp, r * dp, paint)
        canvas.drawCircle((x + r * 0.85f) * dp, (y + r * 0.45f) * dp, r * 0.45f * dp, paint)
        canvas.drawCircle((x - r * 0.9f) * dp, (y + r * 0.2f) * dp, r * 0.3f * dp, paint)
        fill(white(0x80))
        canvas.drawCircle((x - r * 0.3f) * dp, (y - r * 0.35f) * dp, r * 0.25f * dp, paint)
    }

    /** A four-pointed twinkle. */
    private fun sparkle(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        path.reset()
        path.moveTo(x, y - r)
        path.quadTo(x, y, x + r, y)
        path.quadTo(x, y, x, y + r)
        path.quadTo(x, y, x - r, y)
        path.quadTo(x, y, x, y - r)
        fill(color)
        canvas.drawPath(path, paint)
    }
}
