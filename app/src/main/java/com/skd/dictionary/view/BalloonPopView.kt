package com.skd.dictionary.view

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * The balloon game's sky: balloons float up, each carrying a picture, a letter or a word. A tap
 * on the one that is asked for pops it in a burst of colour; a tap on another makes it wobble.
 */
class BalloonPopView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onPopped(label: String)
        fun onMissed(label: String)
    }

    var listener: Listener? = null

    private class Balloon(
        val label: String,
        var x: Float,
        var y: Float,
        val speed: Float,
        val color: Int,
        val sway: Float,
        var wobble: Float = 0f,
        var age: Float = 0f,
    )

    private class Bit(var x: Float, var y: Float, val dx: Float, val dy: Float, val color: Int, var life: Float)

    private val density = resources.displayMetrics.density
    private val balloons = mutableListOf<Balloon>()
    private val bits = mutableListOf<Bit>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        color = 0xFFFFFFFF.toInt()
    }
    private val path = Path()
    private val oval = RectF()
    private val colors = intArrayOf(
        0xFFFF5A5F.toInt(), 0xFF3D8BFF.toInt(), 0xFF2EC27E.toInt(), 0xFFFF9F1C.toInt(),
        0xFFA66CFF.toInt(), 0xFFFF6FB5.toInt(), 0xFF14B8C4.toInt(),
    )
    private var target = ""
    private var choices: List<String> = emptyList()
    private var running = false
    private var last = 0L
    private var untilNext = 0f
    private var spawned = 0

    private val radius get() = 44 * density

    /** Starts a round: balloons with [target] among the [others] float up. */
    fun startRound(target: String, others: List<String>) {
        this.target = target
        choices = others.filter { it != target }
        spawned = 0
        untilNext = 0f
        running = true
        last = 0L
        postInvalidateOnAnimation()
    }

    /** Lets the balloons left drift away, and adds no more. */
    fun endRound() {
        running = false
        balloons.forEach { it.wobble = 0f }
    }

    fun clear() {
        running = false
        balloons.clear()
        bits.clear()
        invalidate()
    }

    private fun spawn() {
        val w = width.toFloat()
        if (w <= 0) return
        // The asked-for balloon comes often, and soon at the start of a round
        val wantTarget = spawned == 1 || Random.nextFloat() < 0.38f && balloons.none { it.label == target }
        val label = if (wantTarget || choices.isEmpty()) target else choices.random()
        val r = radius
        var x = r + Random.nextFloat() * (w - 2 * r)
        repeat(6) {
            if (balloons.none { abs(it.x - x) < 2 * r && it.y > height - 3 * r }) return@repeat
            x = r + Random.nextFloat() * (w - 2 * r)
        }
        balloons += Balloon(
            label, x, height + r * 1.4f,
            speed = (58 + Random.nextFloat() * 36) * density,
            color = colors.random(),
            sway = Random.nextFloat() * 6f,
        )
        spawned++
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        val w = width.toFloat()
        val h = height.toFloat()
        paint.shader = LinearGradient(0f, 0f, 0f, h, 0xFF9AD8FF.toInt(), 0xFFE8F7FF.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt()
        cloud(canvas, w * 0.18f, h * 0.18f)
        cloud(canvas, w * 0.7f, h * 0.32f)
        paint.color = 0xFF9BD67A.toInt()
        path.reset()
        path.moveTo(0f, h - 24 * density)
        path.quadTo(w * 0.5f, h - 52 * density, w, h - 20 * density)
        path.lineTo(w, h); path.lineTo(0f, h); path.close()
        canvas.drawPath(path, paint)

        if (running) {
            untilNext -= dt
            if (untilNext <= 0f && balloons.size < 6) {
                spawn()
                untilNext = 0.85f + Random.nextFloat() * 0.5f
            }
        }
        val gone = mutableListOf<Balloon>()
        for (b in balloons) {
            b.age += dt
            b.y -= b.speed * dt * (if (running) 1f else 2.2f)
            b.wobble *= 0.9f
            if (b.y < -radius * 2.5f) gone += b
            drawBalloon(canvas, b)
        }
        balloons.removeAll(gone)
        val dead = mutableListOf<Bit>()
        for (p in bits) {
            p.life -= dt
            p.x += p.dx * dt
            p.y += p.dy * dt
            if (p.life <= 0) dead += p
            paint.color = p.color
            paint.alpha = (255 * (p.life / 0.6f).coerceIn(0f, 1f)).toInt()
            canvas.drawCircle(p.x, p.y, 5 * density, paint)
        }
        paint.alpha = 255
        bits.removeAll(dead)
        if (running || balloons.isNotEmpty() || bits.isNotEmpty()) postInvalidateOnAnimation()
    }

    private fun drawBalloon(canvas: Canvas, b: Balloon) {
        val r = radius
        val x = b.x + sin(b.age * 1.6f + b.sway) * 6 * density + sin(b.age * 30f) * b.wobble
        val y = b.y
        // string
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f * density
        paint.color = 0xFF7A8699.toInt()
        path.reset()
        path.moveTo(x, y + r * 1.15f)
        path.cubicTo(x - 8 * density, y + r * 1.5f, x + 8 * density, y + r * 1.8f, x, y + r * 2.2f)
        canvas.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        // knot
        paint.color = b.color
        path.reset()
        path.moveTo(x, y + r * 1.05f)
        path.lineTo(x - 6 * density, y + r * 1.22f)
        path.lineTo(x + 6 * density, y + r * 1.22f)
        path.close()
        canvas.drawPath(path, paint)
        // body
        oval.set(x - r, y - r * 1.15f, x + r, y + r * 1.1f)
        canvas.drawOval(oval, paint)
        paint.color = 0x55FFFFFF
        oval.set(x - r * 0.62f, y - r * 0.85f, x - r * 0.22f, y - r * 0.2f)
        canvas.drawOval(oval, paint)
        // what it carries
        val emoji = b.label.codePointAt(0) > 0x2000
        text.textSize = if (emoji) r * 0.95f else if (b.label.length <= 2) r * 0.95f else r * 0.55f
        text.setShadowLayer(if (emoji) 0f else 3 * density, 0f, density, 0x55000000)
        canvas.drawText(b.label, x, y + text.textSize * 0.35f, text)
    }

    private fun cloud(canvas: Canvas, x: Float, y: Float) {
        val r = 14 * density
        canvas.drawCircle(x, y, r, paint)
        canvas.drawCircle(x + r, y - r * 0.5f, r * 1.25f, paint)
        canvas.drawCircle(x + r * 2.2f, y, r, paint)
        canvas.drawRect(x, y - r * 0.2f, x + r * 2.2f, y + r, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_DOWN) return true
        val hit = balloons.lastOrNull { hypot(event.x - it.x, event.y - it.y) < radius * 1.25f } ?: return true
        if (hit.label == target && running) {
            balloons.remove(hit)
            repeat(16) {
                val a = Random.nextFloat() * 6.283f
                val v = (120 + Random.nextFloat() * 220) * density
                bits += Bit(hit.x, hit.y, kotlin.math.cos(a) * v, kotlin.math.sin(a) * v, if (it % 3 == 0) 0xFFFFC203.toInt() else hit.color, 0.6f)
            }
            listener?.onPopped(hit.label)
        } else {
            hit.wobble = 10 * density
            listener?.onMissed(hit.label)
        }
        postInvalidateOnAnimation()
        return true
    }
}
