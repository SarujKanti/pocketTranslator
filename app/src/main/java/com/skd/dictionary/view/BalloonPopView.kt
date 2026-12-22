package com.skd.dictionary.view

import com.skd.dictionary.utils.EmojiText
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
        val dir: Float = 0f,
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

    /** For the youngest children: bigger balloons that float up slowly. */
    var gentle = false

    /** Fish swim across a pond instead of balloons floating up the sky. */
    var fishing = false
        set(value) { field = value; invalidate() }

    /** Rings the asked-for balloon, to help after a few misses. */
    var help = false
        set(value) { field = value; invalidate() }

    private val radius get() = (if (gentle) 54 else 46) * density

    /** Starts a round: balloons with [target] among the [others] float up. */
    fun startRound(target: String, others: List<String>) {
        this.target = target
        help = false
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
        // and always when none is on the way up
        if (fishing) return spawnFish(w)
        val onTheWay = balloons.any { it.label == target && it.y > radius * 2 }
        val wantTarget = spawned == 1 || !onTheWay && spawned > 1 || Random.nextFloat() < 0.38f && !onTheWay
        val label = if (wantTarget || choices.isEmpty()) target else choices.random()
        val r = radius
        var x = r + Random.nextFloat() * (w - 2 * r)
        repeat(6) {
            if (balloons.none { abs(it.x - x) < 2 * r && it.y > height - 3 * r }) return@repeat
            x = r + Random.nextFloat() * (w - 2 * r)
        }
        balloons += Balloon(
            label, x, height + r * 1.4f,
            speed = (if (gentle) 30 + Random.nextFloat() * 12 else 44 + Random.nextFloat() * 24) * density,
            color = colors.random(),
            sway = Random.nextFloat() * 6f,
        )
        spawned++
    }

    /** A fish swims in from the left or the right, in one of four lanes of the pond. */
    private fun spawnFish(w: Float) {
        val h = height.toFloat()
        val onTheWay = balloons.any { it.label == target && (it.dir > 0 && it.x < w * 0.5f || it.dir < 0 && it.x > w * 0.5f) }
        val wantTarget = spawned == 1 || !onTheWay && spawned > 1 || Random.nextFloat() < 0.38f && !onTheWay
        val label = if (wantTarget || choices.isEmpty()) target else choices.random()
        val top = h * 0.36f
        val lanes = (0 until 4).map { top + (h - top - radius * 1.6f) * it / 3f }
        val free = lanes.filter { y -> balloons.none { abs(it.y - y) < radius && (it.x < radius * 4 || it.x > w - radius * 4) } }
        val y = (free.ifEmpty { lanes }).random()
        val dir = if (Random.nextBoolean()) 1f else -1f
        balloons += Balloon(
            label, if (dir > 0) -radius * 1.6f else w + radius * 1.6f, y,
            speed = (if (gentle) 34 + Random.nextFloat() * 14 else 48 + Random.nextFloat() * 26) * density,
            color = colors.random(), sway = Random.nextFloat() * 6f, dir = dir,
        )
        spawned++
    }

    override fun onDraw(canvas: Canvas) {
        if (fishing) return drawPond(canvas)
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
            if (untilNext <= 0f && balloons.size < (if (gentle) 4 else 5)) {
                spawn()
                untilNext = (if (gentle) 1.5f else 1.0f) + Random.nextFloat() * 0.5f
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
        drawPick(canvas)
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

    /** Where a balloon is drawn now: it sways a little from side to side. */
    private fun drawnX(b: Balloon) = if (fishing) b.x + sin(b.age * 30f) * b.wobble
    else b.x + sin(b.age * 1.6f + b.sway) * 6 * density + sin(b.age * 30f) * b.wobble

    /** A fish bobs gently up and down as it swims. */
    private fun drawnY(b: Balloon) = if (fishing) b.y + sin(b.age * 2.2f + b.sway) * 5 * density else b.y

    /** The pond: sky and reeds at the top, water with bubbles below, and fish swimming by. */
    private fun drawPond(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
        last = now
        val w = width.toFloat()
        val h = height.toFloat()
        val shore = h * 0.26f
        paint.shader = LinearGradient(0f, 0f, 0f, shore, 0xFF9AD8FF.toInt(), 0xFFE8F7FF.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, shore, paint)
        paint.shader = LinearGradient(0f, shore, 0f, h, 0xFF4FC3E8.toInt(), 0xFF1E6FB8.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, shore, w, h, paint)
        paint.shader = null
        paint.color = 0xFFFFFFFF.toInt()
        cloud(canvas, w * 0.62f, shore * 0.45f)
        // little waves along the top of the water
        paint.color = 0x66FFFFFF
        val t = now / 1e9f
        var x = -20 * density + (t * 14 * density) % (40 * density)
        while (x < w) {
            canvas.drawCircle(x, shore, 9 * density, paint)
            x += 40 * density
        }
        // rising bubbles
        paint.color = 0x44FFFFFF
        for (i in 0 until 9) {
            val bx = w * ((i * 0.37f + 0.1f) % 1f)
            val by = h - ((t * (24 + i * 5) * density + i * 90 * density) % (h - shore))
            canvas.drawCircle(bx, by, (3 + i % 3 * 2) * density, paint)
        }
        // weeds at the bottom
        paint.color = 0xFF2E9E5B.toInt()
        for (i in 0 until 7) {
            val wx = w * (i + 0.5f) / 7f
            path.reset()
            path.moveTo(wx - 6 * density, h)
            path.quadTo(wx + sin(t * 1.3f + i) * 14 * density, h - 40 * density, wx, h - 70 * density)
            path.quadTo(wx + 4 * density, h - 36 * density, wx + 6 * density, h)
            path.close()
            canvas.drawPath(path, paint)
        }
        if (running) {
            untilNext -= dt
            if (untilNext <= 0f && balloons.size < (if (gentle) 4 else 5)) {
                spawn()
                untilNext = (if (gentle) 1.6f else 1.1f) + Random.nextFloat() * 0.5f
            }
        }
        val gone = mutableListOf<Balloon>()
        for (b in balloons) {
            b.age += dt
            b.x += b.dir * b.speed * dt * (if (running) 1f else 2.4f)
            b.wobble *= 0.9f
            if (b.dir > 0 && b.x > w + radius * 2 || b.dir < 0 && b.x < -radius * 2) gone += b
            drawFish(canvas, b)
        }
        balloons.removeAll(gone)
        drawPick(canvas)
        drawBits(canvas, dt)
        postInvalidateOnAnimation()
    }

    private fun drawFish(canvas: Canvas, b: Balloon) {
        val r = radius
        val x = drawnX(b)
        val y = drawnY(b)
        val d = b.dir
        paint.style = Paint.Style.FILL
        paint.color = b.color
        // tail, waving
        val wag = sin(b.age * 9f) * 6 * density
        path.reset()
        path.moveTo(x - d * r * 1.05f, y)
        path.lineTo(x - d * r * 1.75f, y - r * 0.55f + wag)
        path.lineTo(x - d * r * 1.75f, y + r * 0.55f + wag)
        path.close()
        canvas.drawPath(path, paint)
        // body
        oval.set(x - r * 1.3f, y - r * 0.78f, x + r * 1.3f, y + r * 0.78f)
        canvas.drawOval(oval, paint)
        // a light belly for the word to sit on
        paint.color = 0xF2FFFFFF.toInt()
        oval.set(x - r * 0.95f, y - r * 0.52f, x + r * 0.85f, y + r * 0.6f)
        canvas.drawOval(oval, paint)
        // eye
        paint.color = 0xFF1A2433.toInt()
        canvas.drawCircle(x + d * r * 1.0f, y - r * 0.28f, r * 0.11f, paint)
        if (help && b.label == target) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5 * density
            paint.color = 0xFFFFD43B.toInt()
            oval.set(x - r * 1.45f, y - r * 0.95f, x + r * 1.45f, y + r * 0.95f)
            canvas.drawOval(oval, paint)
            paint.style = Paint.Style.FILL
        }
        val picture = b.label.substringBefore("~").trim()
        val word = if ("~" in b.label) b.label.substringAfter("~").trim() else ""
        text.setShadowLayer(0f, 0f, 0f, 0)
        text.color = 0xFF1A2433.toInt()
        if (word.isNotEmpty()) {
            text.textSize = r * 0.62f
            EmojiText.draw(canvas, picture, x - r * 0.05f, y + r * 0.02f, text)
            text.textSize = r * 0.36f
            canvas.drawText(word, x - r * 0.05f, y + r * 0.48f, text)
        } else {
            text.textSize = if (picture.length <= 4) r * 0.6f else r * 0.44f
            EmojiText.draw(canvas, picture, x - r * 0.05f, y + text.textSize * 0.35f, text)
        }
        text.color = 0xFFFFFFFF.toInt()
    }

    private fun drawBits(canvas: Canvas, dt: Float) {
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
    }

    private fun drawBalloon(canvas: Canvas, b: Balloon) {
        val r = radius
        val x = drawnX(b)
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
        if (help && b.label == target) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5 * density
            paint.color = 0xFFFFD43B.toInt()
            oval.set(x - r * 1.12f, y - r * 1.27f, x + r * 1.12f, y + r * 1.22f)
            canvas.drawOval(oval, paint)
            paint.style = Paint.Style.FILL
        }
        // what it carries: a picture with its word under it ("🐱 ~ cat"), a letter or a word
        val picture = b.label.substringBefore("~").trim()
        val word = if ("~" in b.label) b.label.substringAfter("~").trim() else ""
        val emoji = picture.codePointAt(0) > 0x2000
        if (word.isNotEmpty()) {
            text.setShadowLayer(0f, 0f, 0f, 0)
            text.textSize = r * 0.8f
            EmojiText.draw(canvas, picture, x, y - r * 0.08f, text)
            text.textSize = r * 0.42f
            text.setShadowLayer(3 * density, 0f, density, 0x55000000)
            canvas.drawText(word, x, y + r * 0.62f, text)
            return
        }
        text.textSize = if (emoji) r * 0.95f else if (picture.length <= 2) r * 0.95f else r * 0.55f
        text.setShadowLayer(if (emoji) 0f else 3 * density, 0f, density, 0x55000000)
        EmojiText.draw(canvas, picture, x, y + text.textSize * 0.35f, text)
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
        if (event.actionMasked != MotionEvent.ACTION_DOWN && event.actionMasked != MotionEvent.ACTION_POINTER_DOWN) return true
        // Between rounds the balloons drift away and taps do nothing
        if (!running) return true
        val i = event.actionIndex
        val tx = event.getX(i)
        val ty = event.getY(i)
        // The nearest balloon to the finger, measured where it is drawn; the string counts too,
        // and a generous margin, as small fingers are not precise
        val hit = balloons
            .map {
                it to if (fishing) hypot((tx - drawnX(it)) / 1.4f, ty - drawnY(it))
                else hypot(tx - drawnX(it), (ty - it.y).let { dy -> if (dy > 0) (dy - radius * 0.6f).coerceAtLeast(0f) else dy })
            }
            .filter { it.second < radius * 1.45f }
            .minByOrNull { it.second }?.first ?: return true
        hit(hit)
        return true
    }

    /** A balloon tapped, or picked with the TV remote and OK: popped if it is the one asked for. */
    private fun hit(hit: Balloon) {
        if (hit.label == target) {
            balloons.remove(hit)
            val hx = drawnX(hit)
            repeat(16) {
                val a = Random.nextFloat() * 6.283f
                val v = (120 + Random.nextFloat() * 220) * density
                bits += Bit(hx, drawnY(hit), kotlin.math.cos(a) * v, kotlin.math.sin(a) * v, if (it % 3 == 0) 0xFFFFC203.toInt() else hit.color, 0.6f)
            }
            listener?.onPopped(hit.label)
        } else {
            hit.wobble = 10 * density
            listener?.onMissed(hit.label)
        }
        postInvalidateOnAnimation()
    }

    // ---- the TV remote: left and right pick a balloon on screen, OK pops it ----------------------

    private var picked: Balloon? = null
    private val pickRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF1E88E5.toInt()
    }

    init {
        isFocusable = true
    }

    private fun onScreen() = balloons.filter { drawnY(it) in -radius..height + radius && drawnX(it) in -radius..width + radius }
        .sortedBy { drawnX(it) }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (!running) return super.onKeyDown(keyCode, event)
        val list = onScreen()
        if (list.isEmpty()) return super.onKeyDown(keyCode, event)
        val at = list.indexOf(picked)
        when (keyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> picked = list[(at + 1).coerceAtMost(list.size) % list.size]
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> picked = list[if (at <= 0) list.lastIndex else at - 1]
            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER ->
                (picked?.takeIf { it in balloons } ?: list.first()).let { hit(it) }
            else -> return super.onKeyDown(keyCode, event)
        }
        postInvalidateOnAnimation()
        return true
    }

    /** The ring round the balloon the remote has picked. */
    private fun drawPick(canvas: Canvas) {
        val b = picked?.takeIf { isFocused && it in balloons } ?: return
        pickRing.strokeWidth = 4 * density
        canvas.drawCircle(drawnX(b), drawnY(b), radius * 1.35f, pickRing)
    }
}
