package com.skd.dictionary.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import com.skd.dictionary.utils.DigitStrokes
import com.skd.dictionary.utils.Pt
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

/**
 * A number to write with a finger: each line of each digit is a wide road with a dashed middle, a
 * numbered green dot where it starts and an arrow the way it goes. The finger paints the road in
 * as it follows it; lines are written in order, digit by digit. [onDone] runs when all are done.
 */
class NumberTraceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var onDone: (() -> Unit)? = null
    var onStrokeDone: (() -> Unit)? = null

    private var strokes: List<List<Pt>> = emptyList()
    /** Which stroke is being written, and how far along it the finger has come. */
    private var current = 0
    private var reached = 0
    private var digits = 1
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private val road = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFFE3E8EF.toInt()
    }
    private val roadEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFF9AA5B4.toInt()
    }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0xFF9AA5B4.toInt()
        strokeCap = Paint.Cap.ROUND
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFFFB8C00.toInt()
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF22C55E.toInt() }
    private val dotText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF22C55E.toInt() }
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val path = Path()

    private var demo: android.animation.ValueAnimator? = null

    /**
     * Writes the rest of the number by itself, line by line, the way it is written: to watch on a
     * phone before trying, and the way to write it with a TV remote. [then] runs when it is written.
     */
    fun showMe(then: () -> Unit) {
        stopDemo()
        if (current >= strokes.size) return then()
        // Every point still to write, in order, as (line, point)
        val steps = mutableListOf<Pair<Int, Int>>()
        for (k in current until strokes.size) {
            for (i in (if (k == current) reached else 0)..strokes[k].lastIndex) steps += k to i
        }
        demo = android.animation.ValueAnimator.ofInt(0, steps.lastIndex).apply {
            duration = (steps.size * 18L).coerceIn(900L, 4000L)
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener {
                val (k, i) = steps[it.animatedValue as Int]
                if (k > current) onStrokeDone?.invoke()
                current = k
                reached = i
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (demo !== animation) return
                    current = strokes.size
                    reached = 0
                    invalidate()
                    then()
                }
            })
            start()
        }
    }

    /** Stops writing by itself, without saying it is done. */
    private fun stopDemo() {
        val d = demo
        demo = null
        d?.cancel()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopDemo()
    }

    /** Shows [number] (1 to 99) to write, from its first line. */
    fun show(number: Int) {
        val text = number.toString()
        digits = text.length
        strokes = text.flatMapIndexed { i, c ->
            DigitStrokes.of(c).map { stroke -> stroke.map { Pt(it.x + i * DigitStrokes.WIDTH, it.y) } }
        }
        stopDemo()
        current = 0
        reached = 0
        contentDescription = text
        invalidate()
    }

    val isDone get() = current >= strokes.size

    private fun fit() {
        val boxW = DigitStrokes.WIDTH * digits
        val boxH = DigitStrokes.HEIGHT
        val pad = min(width, height) * 0.08f
        scale = min((width - 2 * pad) / boxW, (height - 2 * pad) / boxH)
        offsetX = (width - boxW * scale) / 2f
        offsetY = (height - boxH * scale) / 2f
    }

    private fun sx(p: Pt) = offsetX + p.x * scale
    private fun sy(p: Pt) = offsetY + p.y * scale

    private fun pathOf(points: List<Pt>, upTo: Int = points.lastIndex): Path {
        path.reset()
        if (points.isEmpty()) return path
        path.moveTo(sx(points[0]), sy(points[0]))
        for (i in 1..upTo.coerceAtMost(points.lastIndex)) path.lineTo(sx(points[i]), sy(points[i]))
        return path
    }

    override fun onDraw(canvas: Canvas) {
        fit()
        val corner = min(width, height) * 0.06f
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner, paper)
        val wide = 18f * scale
        road.strokeWidth = wide
        roadEdge.strokeWidth = wide + 3f * scale
        ink.strokeWidth = wide * 0.9f
        guide.strokeWidth = 1.6f * scale
        guide.pathEffect = DashPathEffect(floatArrayOf(4f * scale, 4f * scale), 0f)
        for (s in strokes) canvas.drawPath(pathOf(s), roadEdge)
        for (s in strokes) canvas.drawPath(pathOf(s), road)
        for (s in strokes) canvas.drawPath(pathOf(s), guide)
        // Lines already written, and the part of this one the finger has painted
        for (i in strokes.indices) {
            when {
                i < current -> canvas.drawPath(pathOf(strokes[i]), ink)
                i == current && reached > 0 -> canvas.drawPath(pathOf(strokes[i], reached), ink)
            }
        }
        if (current < strokes.size) {
            val s = strokes[current]
            val start = s[reached.coerceAtMost(s.lastIndex)]
            val r = 9f * scale
            canvas.drawCircle(sx(start), sy(start), r, dot)
            dotText.textSize = r * 1.3f
            canvas.drawText((current + 1).toString(), sx(start), sy(start) + r * 0.45f, dotText)
            // An arrow a little way on, pointing the way to go
            val ahead = (reached + 6).coerceAtMost(s.lastIndex)
            val from = s[(ahead - 1).coerceAtLeast(0)]
            val to = s[ahead]
            if (ahead > reached) drawArrow(canvas, sx(to), sy(to), atan2(sy(to) - sy(from), sx(to) - sx(from)), 6f * scale)
        }
    }

    private fun drawArrow(canvas: Canvas, x: Float, y: Float, angle: Float, size: Float) {
        canvas.save()
        canvas.rotate(Math.toDegrees(angle.toDouble()).toFloat(), x, y)
        path.reset()
        path.moveTo(x + size, y)
        path.lineTo(x - size, y - size)
        path.lineTo(x - size * 0.4f, y)
        path.lineTo(x - size, y + size)
        path.close()
        canvas.drawPath(path, arrow)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (current >= strokes.size) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                for (h in 0 until event.historySize) follow(event.getHistoricalX(h), event.getHistoricalY(h))
                follow(event.x, event.y)
            }
            MotionEvent.ACTION_UP -> performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /** Moves the painted part on while the finger stays on the road, just ahead of what is done. */
    private fun follow(x: Float, y: Float) {
        val s = strokes.getOrNull(current) ?: return
        val reach = 16f * scale
        var moved = false
        // Only a little way ahead, so a line can't be filled by touching its far end
        for (i in reached until (reached + 8).coerceAtMost(s.size)) {
            if (hypot(sx(s[i]) - x, sy(s[i]) - y) < reach) {
                reached = i
                moved = true
            }
        }
        if (!moved) return
        if (reached >= s.lastIndex - 1) {
            current++
            reached = 0
            onStrokeDone?.invoke()
            if (current >= strokes.size) onDone?.invoke()
        }
        invalidate()
    }
}
