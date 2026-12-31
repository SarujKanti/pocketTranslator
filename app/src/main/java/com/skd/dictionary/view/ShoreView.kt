package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * The waving edge between a Home card's picture and its name: a slow wave of the name panel's
 * [color] with a fainter one behind it. It moves by itself and does nothing on a tap.
 */
class ShoreView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var color = -1
        set(value) {
            field = value
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val seen = Rect()

    /** How far the wave has moved towards its next crest, from 0 to 1. */
    private var moved = 0f
    private var drawnAt = 0L

    private val flow = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = FLOW_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            moved = it.animatedValue as Float
            // Slow water needs no more than half the screen's frames, and none while scrolled away
            val now = SystemClock.uptimeMillis()
            if (now - drawnAt >= FRAME_MS && getGlobalVisibleRect(seen)) {
                drawnAt = now
                invalidate()
            }
        }
    }

    /** It only moves while it can be seen. */
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (!isVisible) flow.cancel() else if (!flow.isStarted) flow.start()
    }

    override fun onDetachedFromWindow() {
        flow.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        wave(canvas, -moved + 0.4f, height * 0.42f, (color and 0xFFFFFF) or (0x80 shl 24))
        wave(canvas, moved, height * 0.66f, color)
    }

    private fun wave(canvas: Canvas, shift: Float, middle: Float, color: Int) {
        val length = LENGTH * dp
        val rise = RISE * dp
        path.reset()
        path.moveTo(0f, height.toFloat())
        var x = 0f
        while (x < width + STEP * dp) {
            path.lineTo(x, middle + rise * sin(2 * PI * (x / length + shift)).toFloat())
            x += STEP * dp
        }
        path.lineTo(x, height.toFloat())
        path.close()
        paint.color = color
        canvas.drawPath(path, paint)
    }

    private companion object {
        const val FLOW_MS = 2800L
        const val FRAME_MS = 32L
        const val LENGTH = 90
        const val RISE = 4
        const val STEP = 6
    }
}
