package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import kotlin.math.hypot

/**
 * Rings running out from the top right corner of a picture card, to show which one Play All is
 * saying. Nothing changes size on the screen.
 */
class WaveView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    var ringColor = -1

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    /** How far the rings have run, from 0 to 1; below 0 when there are none. */
    private var run = -1f

    private val rings = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = SPLASH_MS
        interpolator = LinearInterpolator()
        addUpdateListener {
            run = it.animatedValue as Float
            invalidate()
        }
        doOnEnd {
            run = -1f
            invalidate()
        }
    }

    /** Sends the rings out. */
    fun splash() {
        rings.cancel()
        rings.start()
    }

    override fun onDetachedFromWindow() {
        rings.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (run < 0f) return
        val x = width - 36 * dp
        val y = 44 * dp
        val reach = hypot(width.toFloat(), height.toFloat())
        for (ring in 0 until RINGS) {
            val gone = run * (1f + (RINGS - 1) * GAP) - ring * GAP
            if (gone <= 0f || gone >= 1f) continue
            paint.strokeWidth = (3 + 9 * (1f - gone)) * dp
            paint.color = (ringColor and 0xFFFFFF) or ((0xC0 * (1f - gone)).toInt() shl 24)
            canvas.drawCircle(x, y, 30 * dp + gone * reach, paint)
        }
    }

    private companion object {
        const val SPLASH_MS = 550L
        const val RINGS = 3
        const val GAP = 0.2f
    }
}
