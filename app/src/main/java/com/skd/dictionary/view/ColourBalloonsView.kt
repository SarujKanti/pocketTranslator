package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import com.skd.dictionary.utils.Palette
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Big balloons of a few colours float slowly up and around; a tap pops one. [onTap] hears the
 * colour of the balloon that was touched and says whether it was the one to pop.
 */
class ColourBalloonsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onTap: ((String) -> Boolean)? = null

    private class Balloon(val colour: String, var x: Float, var y: Float, val phase: Float, var popped: Float = -1f)

    private val balloons = mutableListOf<Balloon>()
    private var clock = 0f
    private var help = ""
    private var ticker: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF262626.toInt()
        strokeWidth = 4f
    }
    private val string = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF5B6470.toInt()
        strokeWidth = 3f
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFFFFB300.toInt()
    }
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF }
    private val tail = Path()

    /** Sends up one balloon of each colour in [colours], spread across the sky. */
    fun start(colours: List<String>) {
        balloons.clear()
        help = ""
        val n = colours.size
        colours.forEachIndexed { i, c ->
            balloons += Balloon(c, (i + 0.5f) / n, 1.15f + 0.18f * ((i * 7) % 3), i * 1.7f)
        }
        ticker?.cancel()
        ticker = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1000
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            var last = System.nanoTime()
            addUpdateListener {
                val now = System.nanoTime()
                step(((now - last) / 1e9f).coerceAtMost(0.05f))
                last = now
            }
            start()
        }
    }

    /** A gold ring round the balloon of [colour]: help after a few misses. */
    fun showHelp(colour: String) {
        help = colour
    }

    fun stop() {
        ticker?.cancel()
        ticker = null
        balloons.clear()
        invalidate()
    }

    private fun step(dt: Float) {
        clock += dt
        for (b in balloons) {
            if (b.popped >= 0f) {
                b.popped += dt
                continue
            }
            // Slow enough to catch: across the screen in about nine seconds, then round again
            b.y -= dt * 0.11f
            if (b.y < -0.25f) b.y = 1.2f
        }
        balloons.removeAll { it.popped > 0.4f }
        invalidate()
    }

    private fun radius() = min(width / 6.5f, height / 5.5f)

    private fun centreX(b: Balloon) = width * b.x + radius() * 0.35f * sin(clock * 1.3f + b.phase)
    private fun centreY(b: Balloon) = height * b.y

    override fun onDraw(canvas: Canvas) {
        val r = radius()
        edge.strokeWidth = r / 18f
        for (b in balloons) {
            val cx = centreX(b)
            val cy = centreY(b)
            if (b.popped >= 0f) {
                // A ring of little bits flies out where it popped
                paint.color = Palette.of(b.colour)
                val spread = r * (1f + b.popped * 4f)
                for (k in 0 until 10) {
                    val a = Math.PI * 2 * k / 10
                    canvas.drawCircle(cx + (spread * Math.cos(a)).toFloat(), cy + (spread * Math.sin(a)).toFloat(), r / 7f, paint)
                }
                continue
            }
            tail.reset()
            tail.moveTo(cx, cy + r * 1.2f)
            tail.cubicTo(cx - r * 0.3f, cy + r * 1.6f, cx + r * 0.3f, cy + r * 2.0f, cx, cy + r * 2.5f)
            canvas.drawPath(tail, string)
            paint.color = Palette.of(b.colour)
            canvas.drawOval(cx - r, cy - r * 1.2f, cx + r, cy + r * 1.2f, paint)
            canvas.drawOval(cx - r, cy - r * 1.2f, cx + r, cy + r * 1.2f, edge)
            canvas.drawOval(cx - r * 0.55f, cy - r * 0.85f, cx - r * 0.15f, cy - r * 0.25f, shine)
            if (b.colour == help) {
                ring.strokeWidth = r / 8f
                canvas.drawOval(cx - r * 1.2f, cy - r * 1.4f, cx + r * 1.2f, cy + r * 1.4f, ring)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            val r = radius()
            val hit = balloons.filter { it.popped < 0f }.minByOrNull { hypot(centreX(it) - event.x, centreY(it) - event.y) }
                ?.takeIf { hypot(centreX(it) - event.x, centreY(it) - event.y) < r * 1.4f }
            if (hit != null && onTap?.invoke(hit.colour) == true) hit.popped = 0f
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        ticker?.cancel()
    }
}
