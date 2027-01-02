package com.skd.dictionary.view

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable

/**
 * The Translate button's picture: the Hindi अ and the English A on two overlapping tiles.
 * The letters are drawn with the phone's own fonts, so they always have their true shapes.
 */
class TranslateIcon(private val density: Float) : Drawable() {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val glyph = Rect()
    private val tile = RectF()

    override fun getIntrinsicWidth(): Int = (SIZE * density).toInt()
    override fun getIntrinsicHeight(): Int = (SIZE * density).toInt()

    override fun draw(canvas: Canvas) {
        canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        canvas.scale(bounds.width() / SIZE, bounds.height() / SIZE)
        // The Indian letter behind, the English one in front of it
        tile(canvas, 1f, 1f, BLUE, Color.WHITE, INDIAN, Color.WHITE)
        tile(canvas, 17f, 17f, Color.WHITE, BLUE, ENGLISH, BLUE)
        canvas.restore()
    }

    private fun tile(canvas: Canvas, left: Float, top: Float, body: Int, rim: Int, text: String, ink: Int) {
        tile.set(left, top, left + TILE, top + TILE)
        fill.color = body
        canvas.drawRoundRect(tile, CORNER, CORNER, fill)
        edge.color = rim
        edge.strokeWidth = 1.5f
        canvas.drawRoundRect(tile, CORNER, CORNER, edge)
        letter.color = ink
        letter.textSize = 14f
        letter.getTextBounds(text, 0, text.length, glyph)
        canvas.drawText(text, tile.centerX(), tile.centerY() - glyph.exactCenterY(), letter)
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
        edge.alpha = alpha
        letter.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
        edge.colorFilter = colorFilter
        letter.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        /** Everything below is in dp on a square of this size. */
        const val SIZE = 40f
        const val TILE = 22f
        const val CORNER = 6f
        const val INDIAN = "अ"
        const val ENGLISH = "A"
        val BLUE = Color.rgb(0x1B, 0x5F, 0xE0)
    }
}
