package com.skd.dictionary.view

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * A comic-book page behind a story picture: a bright panel with a dot pattern like printed comics,
 * a thick ink border and a hard shadow down and to the right. [shadow] pixels on the right and at
 * the bottom are kept for that shadow, so the view needs that much padding there.
 */
class ComicPageDrawable(
    private val fill: Int,
    private val dots: Int,
    private val ink: Int,
    private val border: Float,
    private val radius: Float,
    private val shadow: Float,
    private val dotGap: Float,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val page = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        page.set(b.left + border / 2, b.top + border / 2, b.right - shadow - border / 2, b.bottom - shadow - border / 2)
        // The hard shadow, like a printed panel lifted off the page
        paint.style = Paint.Style.FILL
        paint.color = ink
        canvas.drawRoundRect(page.left + shadow, page.top + shadow, page.right + shadow, page.bottom + shadow, radius, radius, paint)
        paint.color = fill
        canvas.drawRoundRect(page, radius, radius, paint)
        // Printed dots, in rows set off from each other
        canvas.save()
        canvas.clipRect(page)
        paint.color = dots
        val r = dotGap * 0.16f
        var row = 0
        var y = page.top + dotGap / 2
        while (y < page.bottom) {
            var x = page.left + dotGap / 2 + if (row % 2 == 1) dotGap / 2 else 0f
            while (x < page.right) {
                canvas.drawCircle(x, y, r, paint)
                x += dotGap
            }
            y += dotGap * 0.87f
            row++
        }
        canvas.restore()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = border
        paint.color = ink
        canvas.drawRoundRect(page, radius, radius, paint)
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
