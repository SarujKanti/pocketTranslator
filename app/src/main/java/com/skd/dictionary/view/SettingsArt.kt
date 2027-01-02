package com.skd.dictionary.view

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** A clock ring that fills with the minutes of play allowed in a day. */
class DialDrawable(private val density: Float, track: Int, fill: Int) : Drawable() {

    private val trackPaint = ring(track)
    private val fillPaint = ring(fill)
    private val oval = RectF()

    /** How much of the ring is filled, from 0 to 1. */
    var share = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidateSelf()
        }

    private fun ring(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = WIDTH_DP * density
        color = colour
    }

    override fun draw(canvas: Canvas) {
        oval.set(bounds)
        val half = trackPaint.strokeWidth / 2
        oval.inset(half, half)
        canvas.drawOval(oval, trackPaint)
        // Starts at twelve o'clock, as a clock does
        if (share > 0f) canvas.drawArc(oval, -90f, 360f * share, false, fillPaint)
    }

    override fun setAlpha(alpha: Int) {
        trackPaint.alpha = alpha
        fillPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        trackPaint.colorFilter = colorFilter
        fillPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val WIDTH_DP = 9f
    }
}

/** A wavy line drawn as thick as the chosen pencil writes. */
class SquiggleDrawable(private val density: Float, colour: Int) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = colour
    }
    private val path = Path()

    var thicknessDp = 12f
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        paint.strokeWidth = thicknessDp * density
        val left = bounds.left + SIDE_DP * density
        val step = (bounds.width() - 2 * SIDE_DP * density) / WAVES
        val middle = bounds.exactCenterY()
        val rise = bounds.height() * 0.28f
        path.rewind()
        path.moveTo(left, middle)
        repeat(WAVES) { wave ->
            val start = left + wave * step
            val up = if (wave % 2 == 0) -rise else rise
            path.quadTo(start + step / 2, middle + up * 2, start + step, middle)
        }
        canvas.drawPath(path, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val SIDE_DP = 22f
        const val WAVES = 4
    }
}
