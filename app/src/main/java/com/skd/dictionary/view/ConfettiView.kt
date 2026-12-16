package com.skd.dictionary.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Party pieces over a game: [burst] throws stars and paper from a point (a right answer), and
 * [rain] lets them fall over the whole screen (a game finished). It never takes a touch.
 */
class ConfettiView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private class Piece(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var turn: Float, val spin: Float, val size: Float, val color: Int, val star: Boolean,
    )

    private val density = resources.displayMetrics.density
    private val pieces = mutableListOf<Piece>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val starPath = Path()
    private var last = 0L
    private var left = 0f

    private val colors = intArrayOf(
        0xFFFFC83D.toInt(), 0xFFFF6B8B.toInt(), 0xFF4FC3F7.toInt(),
        0xFF7ED957.toInt(), 0xFFB388FF.toInt(), 0xFFFF9F43.toInt(),
    )

    private val ticker = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { step() }
    }

    init {
        isClickable = false
        isFocusable = false
    }

    /** Stars and paper fly up and out from (x, y), in this view's coordinates. */
    fun burst(x: Float, y: Float, count: Int = 28) {
        repeat(count) {
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = (260 + Random.nextFloat() * 520) * density
            pieces += piece(x, y, cos(angle) * speed, sin(angle) * speed - 380 * density)
        }
        go(1.6f)
    }

    /** Paper and stars fall from the top over the whole width. */
    fun rain(count: Int = 90) {
        repeat(count) {
            pieces += piece(
                Random.nextFloat() * width, -Random.nextFloat() * height * 0.6f,
                (Random.nextFloat() - 0.5f) * 160 * density, (80 + Random.nextFloat() * 200) * density,
            )
        }
        go(4f)
    }

    fun clear() {
        pieces.clear()
        ticker.cancel()
        invalidate()
    }

    private fun piece(x: Float, y: Float, vx: Float, vy: Float) = Piece(
        x, y, vx, vy, Random.nextFloat() * 360f, (Random.nextFloat() - 0.5f) * 720f,
        (6 + Random.nextFloat() * 8) * density, colors.random(), Random.nextInt(3) == 0,
    )

    private fun go(seconds: Float) {
        left = maxOf(left, seconds)
        last = System.nanoTime()
        if (!ticker.isStarted) ticker.start()
    }

    private fun step() {
        val now = System.nanoTime()
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        left -= dt
        val gravity = 900 * density
        val it = pieces.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.vy += gravity * dt
            p.vx *= 0.99f
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.turn += p.spin * dt
            if (p.y > height + 40 * density) it.remove()
        }
        if (pieces.isEmpty() && left <= 0f) ticker.cancel()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        for (p in pieces) {
            paint.color = p.color
            canvas.save()
            canvas.translate(p.x, p.y)
            canvas.rotate(p.turn)
            if (p.star) {
                star(p.size * 1.3f)
                canvas.drawPath(starPath, paint)
            } else {
                canvas.drawRect(-p.size / 2, -p.size / 4, p.size / 2, p.size / 4, paint)
            }
            canvas.restore()
        }
    }

    private fun star(r: Float) {
        starPath.reset()
        for (i in 0 until 10) {
            val radius = if (i % 2 == 0) r else r * 0.45f
            val a = Math.PI / 5 * i - Math.PI / 2
            val px = (cos(a) * radius).toFloat()
            val py = (sin(a) * radius).toFloat()
            if (i == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
    }

    override fun onDetachedFromWindow() {
        ticker.cancel()
        super.onDetachedFromWindow()
    }
}
