package com.skd.dictionary.view

import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import kotlin.math.max

/**
 * The round badge on a language's tab, with a letter of its script in the middle. The letter is
 * centred by its own outline, as the scripts sit at very different heights on a line.
 */
class LetterBadge(
    private val letter: String,
    private val size: Int,
    private val circle: ColorStateList,
    private val ink: ColorStateList
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val box = Rect()

    override fun draw(canvas: Canvas) {
        val x = bounds.exactCenterX()
        val y = bounds.exactCenterY()
        paint.color = circle.getColorForState(state, circle.defaultColor)
        canvas.drawCircle(x, y, size / 2f, paint)

        paint.color = ink.getColorForState(state, ink.defaultColor)
        paint.textSize = size * 0.56f
        paint.getTextBounds(letter, 0, letter.length, box)
        // A wide letter is drawn smaller, so it stays inside the circle
        val fit = size * 0.7f / max(1, max(box.width(), box.height()))
        if (fit < 1f) {
            paint.textSize *= fit
            paint.getTextBounds(letter, 0, letter.length, box)
        }
        canvas.drawText(letter, x, y - box.exactCenterY(), paint)
    }

    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size

    override fun isStateful() = true

    override fun onStateChange(state: IntArray): Boolean {
        invalidateSelf()
        return true
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
