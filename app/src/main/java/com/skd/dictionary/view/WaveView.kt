package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.animation.doOnEnd
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Water at the top right corner of a Home card. While [idle], the edge of the half circle there
 * keeps rippling; a tap sends rings running out from it. Nothing changes size on the screen.
 *
 * The wavy shapes are drawn once, shared by every card, and then only turned: turning a circle of
 * waves by one crest looks just like the waves running along it, and costs the phone very little.
 */
class WaveView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    /** The colour of a tap's rings; white suits the deep colours of the Home cards. */
    var ringColor = -1

    /** Whether it keeps waving without being touched. */
    var idle = true
        set(value) {
            field = value
            flow(isShown)
            invalidate()
        }

    private val dp = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val seen = Rect()

    /** How far the water has turned towards its next crest, from 0 to 1. */
    private var turned = 0f
    private var drawnAt = 0L
    /** How far the rings of a tap have run, from 0 to 1; below 0 when there are none. */
    private var run = -1f

    private val ripple = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = FLOW_MS
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            turned = it.animatedValue as Float
            // Slow water needs no more than half the screen's frames, and none while scrolled away
            val now = SystemClock.uptimeMillis()
            if (now - drawnAt >= FRAME_MS && getGlobalVisibleRect(seen)) {
                drawnAt = now
                invalidate()
            }
        }
    }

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

    /** Sends the rings out, as the card is tapped. */
    fun splash() {
        rings.cancel()
        rings.start()
    }

    /** It only moves while it can be seen. */
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        flow(isVisible)
    }

    override fun onDetachedFromWindow() {
        ripple.cancel()
        rings.cancel()
        super.onDetachedFromWindow()
    }

    private fun flow(shown: Boolean) {
        if (!shown || !idle) ripple.cancel() else if (!ripple.isStarted) ripple.start()
    }

    override fun onDraw(canvas: Canvas) {
        val x = width - 36 * dp
        val y = 44 * dp
        if (idle) {
            // Two layers running against each other, each by one crest, so the loop has no jump
            water(canvas, x, y, OUTER, turned)
            water(canvas, x, y, INNER, -turned)
        }
        if (run >= 0f) splashes(canvas, x, y)
    }

    private fun water(canvas: Canvas, x: Float, y: Float, layer: Layer, crest: Float) {
        val picture = picture(layer, dp)
        canvas.save()
        canvas.rotate(crest * 360f / layer.crests, x, y)
        paint.style = Paint.Style.FILL
        paint.color = white(0xFF)
        canvas.drawBitmap(picture, x - picture.width / 2f, y - picture.height / 2f, paint)
        canvas.restore()
    }

    private fun splashes(canvas: Canvas, x: Float, y: Float) {
        val reach = hypot(width.toFloat(), height.toFloat())
        paint.style = Paint.Style.STROKE
        for (ring in 0 until RINGS) {
            val gone = run * (1f + (RINGS - 1) * GAP) - ring * GAP
            if (gone <= 0f || gone >= 1f) continue
            paint.strokeWidth = (3 + 9 * (1f - gone)) * dp
            paint.color = (ringColor and 0xFFFFFF) or ((0xC0 * (1f - gone)).toInt() shl 24)
            canvas.drawCircle(x, y, 30 * dp + gone * reach, paint)
        }
    }

    private fun white(alpha: Int) = (alpha shl 24) or 0xFFFFFF

    /** A circle whose edge has [crests] waves [height] dp high, with a light line along it. */
    private data class Layer(val radius: Int, val height: Int, val crests: Int, val fill: Int, val edge: Int)

    private companion object {
        val OUTER = Layer(radius = 88, height = 7, crests = 8, fill = 0x26, edge = 0x59)
        val INNER = Layer(radius = 60, height = 6, crests = 6, fill = 0x38, edge = 0x8C)

        private val pictures = HashMap<Layer, Bitmap>()

        /** The layer's shape as a see-through stencil, drawn the first time it is asked for. */
        fun picture(layer: Layer, dp: Float): Bitmap = pictures.getOrPut(layer) {
            val half = ceil((layer.radius + layer.height + 2) * dp).toInt()
            val bitmap = Bitmap.createBitmap(half * 2, half * 2, Bitmap.Config.ALPHA_8)
            val path = Path()
            for (step in 0 until STEPS) {
                val angle = (2 * PI * step / STEPS).toFloat()
                val r = (layer.radius + layer.height * sin(layer.crests * angle)) * dp
                if (step == 0) path.moveTo(half + r * cos(angle), half + r * sin(angle))
                else path.lineTo(half + r * cos(angle), half + r * sin(angle))
            }
            path.close()
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = layer.fill shl 24
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2 * dp
            paint.color = layer.edge shl 24
            canvas.drawPath(path, paint)
            bitmap
        }

        const val FRAME_MS = 32L
        const val FLOW_MS = 3000L
        const val SPLASH_MS = 550L
        const val STEPS = 90
        const val RINGS = 3
        const val GAP = 0.2f
    }
}
