package com.skd.dictionary.utils

import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Follows a child driving a toy along the lines of a letter, one line at a time.
 *
 * The toy waits beside the letter. The child picks it up, brings it to the glowing start of
 * the current line and drives it along; after each line they bring it to the next start.
 * Everything is in view pixels, so [near] says how far from a line the finger may stray.
 */
class StrokeTracker(
    private val strokes: List<Stroke>,
    private val near: Float,
    private val grab: Float,
    park: Pt
) {
    /** How far along each line the toy has driven, as a point index. */
    val reached = IntArray(strokes.size)

    /** The line being traced; equals the number of lines once the letter is finished. */
    var current = 0
        private set

    /** Where the toy sits. */
    var tip = park
        private set

    /** The way the toy faces, in degrees: 0 is right, 90 is down. */
    var angle = 0f
        private set

    /** True once the toy is on the current line and driving along it. */
    var onLine = false
        private set

    val isDone get() = current >= strokes.size

    /** The toy is picked up by touching it, or near it for small fingers. */
    fun canGrab(p: Pt) = hypot(p.x - tip.x, p.y - tip.y) < max(grab, near * 2.2f)

    fun reset(park: Pt) {
        reached.fill(0)
        current = 0
        tip = park
        angle = 0f
        onLine = false
    }

    /** Pulls the toy's middle back inside the given edges, when it is off the line. */
    fun keepIn(left: Float, top: Float, right: Float, bottom: Float) {
        if (onLine) return
        tip = Pt(tip.x.coerceIn(left, right), tip.y.coerceIn(top, bottom))
    }

    /** The toy is in the child's hand at [p]. It rides along the line once it reaches the start. */
    fun carry(p: Pt) {
        if (isDone) return
        if (onLine) {
            follow(p)
            return
        }
        val start = strokes[current][reached[current]]
        if (hypot(p.x - start.x, p.y - start.y) < near * START_REACH) {
            onLine = true
            tip = start
            follow(p)
            return
        }
        val was = tip
        tip = p
        if (hypot(p.x - was.x, p.y - was.y) > TURN_AFTER) {
            angle = Math.toDegrees(atan2((p.y - was.y).toDouble(), (p.x - was.x).toDouble())).toFloat()
        }
    }

    /** The toy rides along the current line, as far as the finger has followed it. */
    private fun follow(p: Pt) {
        var moved = false
        while (current < strokes.size) {
            val points = strokes[current]
            val from = reached[current]
            var to = from
            for (j in min(from + AHEAD, points.lastIndex) downTo from + 1) {
                if (hypot(p.x - points[j].x, p.y - points[j].y) < near) {
                    to = j
                    break
                }
            }
            if (to == from) break
            reached[current] = to
            moved = true
            if (to >= points.size - FINISH_WITHIN) {
                reached[current] = points.lastIndex
                current++
                // The next line starts somewhere else: the child brings the toy to its glow.
                onLine = false
                break
            }
        }
        if (!moved) return
        val points = strokes[min(current, strokes.lastIndex)]
        val at = if (current < strokes.size) reached[current] else points.lastIndex
        val head = points[at]
        val prev = points[max(0, at - 1)]
        tip = head
        if (at > 0) {
            angle = Math.toDegrees(atan2((head.y - prev.y).toDouble(), (head.x - prev.x).toDouble())).toFloat()
        }
    }

    private companion object {
        /** How many points the finger may skip ahead along a line. */
        const val AHEAD = 3

        /** A line counts as finished this close to its last point. */
        const val FINISH_WITHIN = 3

        /** The toy snaps onto the line when brought this close (times [near]) to its start. */
        const val START_REACH = 1.6f
        const val TURN_AFTER = 3f
    }
}
