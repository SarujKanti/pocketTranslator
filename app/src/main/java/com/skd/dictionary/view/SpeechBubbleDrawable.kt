package com.skd.dictionary.view

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable

/** A comic's speech bubble: a round white cloud with an ink line and a tail at the bottom left. */
class SpeechBubbleDrawable(private val ink: Int, private val line: Float, private val tail: Float) : Drawable() {

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ink
        style = Paint.Style.STROKE
        strokeWidth = line
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        super.onBoundsChange(bounds)
        path.reset()
        val inset = line
        val body = RectF(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - tail - inset)
        val r = minOf(body.height() / 2f, body.width() / 3f)
        path.addRoundRect(body, r, r, Path.Direction.CW)
        val tip = Path().apply {
            val x = body.left + body.width() * 0.22f
            moveTo(x, body.bottom - line)
            lineTo(x - tail * 0.7f, bounds.bottom - inset)
            lineTo(x + tail * 0.9f, body.bottom - line)
            close()
        }
        path.op(tip, Path.Op.UNION)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawPath(path, fill)
        canvas.drawPath(path, stroke)
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
        stroke.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
