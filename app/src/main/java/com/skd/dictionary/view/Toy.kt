package com.skd.dictionary.view

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.annotation.StringRes
import com.skd.dictionary.R

/**
 * What the child drives over a letter. [trail] is the colour it leaves behind, and [turns]
 * says whether it faces the way it is going (a pencil always points the same way).
 */
enum class Toy(@StringRes val label: Int, val trail: Int, val turns: Boolean) {
    Car(R.string.toy_car, 0xFFFF6B35.toInt(), true),
    Rocket(R.string.toy_rocket, 0xFF8A4CFC.toInt(), true),
    Pencil(R.string.toy_pencil, 0xFF0EA5E9.toInt(), false);

    /**
     * Draws the toy facing right with its middle at the origin, in a space about 82 wide and
     * 60 tall. The pencil is drawn with its tip at the origin, the spot it writes with.
     */
    fun draw(canvas: Canvas) = ToyArt.draw(canvas, this)
}

/** Simple drawings of the toys; final artwork can replace them without touching the games. */
private object ToyArt {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rect = RectF()
    private val path = Path()

    fun draw(canvas: Canvas, toy: Toy) = when (toy) {
        Toy.Car -> car(canvas)
        Toy.Rocket -> rocket(canvas)
        Toy.Pencil -> pencil(canvas)
    }

    private fun box(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
        rect.set(x, y, x + w, y + h)
        fill.color = color
        canvas.drawRoundRect(rect, r, r, fill)
    }

    private fun outlined(canvas: Canvas, color: Int, stroke: Int, width: Float) {
        fill.color = color
        canvas.drawPath(path, fill)
        outline.color = stroke
        outline.strokeWidth = width
        outline.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path, outline)
    }

    private fun car(canvas: Canvas) {
        for ((x, y) in listOf(-22f to -26f, 8f to -26f, -22f to 16f, 8f to 16f)) {
            box(canvas, x, y, 16f, 10f, 4f, 0xFF181C20.toInt())
        }
        rect.set(-32f, -20f, 32f, 20f)
        fill.color = 0xFFFF6B35.toInt()
        canvas.drawRoundRect(rect, 15f, 15f, fill)
        outline.color = 0xFFFFFFFF.toInt()
        outline.strokeWidth = 3f
        canvas.drawRoundRect(rect, 15f, 15f, outline)
        box(canvas, -10f, -13f, 25f, 26f, 7f, 0xFFE0F2FE.toInt())
        fill.color = 0xFFFFBE0B.toInt()
        canvas.drawCircle(26f, -10f, 4f, fill)
        canvas.drawCircle(26f, 10f, 4f, fill)
    }

    private fun rocket(canvas: Canvas) {
        fill.color = 0xFFFFBE0B.toInt()
        path.reset()
        path.moveTo(-24f, 0f); path.lineTo(-42f, -9f); path.lineTo(-35f, 0f); path.lineTo(-42f, 9f)
        path.close()
        canvas.drawPath(path, fill)

        fill.color = 0xFFC2410C.toInt()
        path.reset()
        path.moveTo(-14f, -13f); path.lineTo(-30f, -25f); path.lineTo(-2f, -15f); path.close()
        path.moveTo(-14f, 13f); path.lineTo(-30f, 25f); path.lineTo(-2f, 15f); path.close()
        canvas.drawPath(path, fill)

        path.reset()
        path.moveTo(-24f, -15f); path.lineTo(9f, -15f); path.quadTo(29f, -9f, 34f, 0f)
        path.quadTo(29f, 9f, 9f, 15f); path.lineTo(-24f, 15f); path.close()
        outlined(canvas, 0xFFFFFFFF.toInt(), 0xFF712AE2.toInt(), 4f)
        fill.color = 0xFF0EA5E9.toInt()
        canvas.drawCircle(7f, 0f, 7f, fill)
    }

    private fun pencil(canvas: Canvas) {
        canvas.save()
        canvas.rotate(40f)
        fill.color = 0xFFF3C892.toInt()
        path.reset()
        path.moveTo(0f, 0f); path.lineTo(-13f, -23f); path.lineTo(13f, -23f); path.close()
        canvas.drawPath(path, fill)
        fill.color = 0xFF181C20.toInt()
        path.reset()
        path.moveTo(0f, 0f); path.lineTo(-4.5f, -8f); path.lineTo(4.5f, -8f); path.close()
        canvas.drawPath(path, fill)
        rect.set(-13f, -66f, 13f, -23f)
        fill.color = 0xFFFFBE0B.toInt()
        canvas.drawRect(rect, fill)
        outline.color = 0xFFFFFFFF.toInt()
        outline.strokeWidth = 2f
        canvas.drawRect(rect, outline)
        box(canvas, -13f, -79f, 26f, 13f, 5f, 0xFFFF8FAB.toInt())
        canvas.restore()
    }
}
