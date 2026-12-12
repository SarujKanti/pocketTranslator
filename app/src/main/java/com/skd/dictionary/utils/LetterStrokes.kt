package com.skd.dictionary.utils

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** A point on the stroke board. */
data class Pt(val x: Float, val y: Float)

/** One line of a letter, as points traced from the first to the last. */
typealias Stroke = List<Pt>

/**
 * English letters drawn as strokes, so a child learns where each line starts and which way
 * it goes. Every letter lives in a [WIDTH] x [HEIGHT] box.
 *
 * Other scripts have no stroke data; the Play mode colours their shape in instead.
 */
object LetterStrokes {

    const val WIDTH = 360f
    const val HEIGHT = 440f

    /** Distance between two points of a stroke, in board units. */
    private const val STEP = 8f

    /** The writing lines small letters sit on, in board units from the top. */
    object Rules {
        const val TOP = 45f
        const val X_HEIGHT = 170f
        const val BASE = 330f
        const val LOW = 420f
    }

    /** The strokes of [letter] (one English letter), or null when it has none. */
    fun of(letter: String): List<Stroke>? = if (letter.length == 1) all[letter[0]] else null

    /** True for letters written between the four writing lines. */
    fun isSmall(letter: String) = letter.length == 1 && letter[0] in 'a'..'z'

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float): Stroke {
        val n = max(1, (hypot(x2 - x1, y2 - y1) / STEP).roundToInt())
        return List(n + 1) { Pt(x1 + (x2 - x1) * it / n, y1 + (y2 - y1) * it / n) }
    }

    private fun line(x1: Int, y1: Int, x2: Int, y2: Int) =
        line(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat())

    /** Angles in degrees: 0 is right, 90 is down, so counting down turns anticlockwise on screen. */
    private fun oval(cx: Int, cy: Int, rx: Int, ry: Int, from: Int, to: Int): Stroke {
        val n = max(1, (abs(to - from) * PI * ((rx + ry) / 2.0) / 180.0 / STEP).roundToInt())
        return List(n + 1) {
            val angle = (from + (to - from).toDouble() * it / n) * PI / 180.0
            Pt((cx + rx * cos(angle)).toFloat(), (cy + ry * sin(angle)).toFloat())
        }
    }

    private fun arc(cx: Int, cy: Int, r: Int, from: Int, to: Int) = oval(cx, cy, r, r, from, to)

    private fun dot(x: Int, y: Int) = line(x, y, x, y + 12)

    // Capitals sit between the top, middle and bottom.
    private const val T = 55
    private const val M = 225
    private const val B = 395

    // Small letters.
    private const val A = 45
    private const val X = 170
    private const val Y = 250
    private const val BASE = 330
    private const val D = 420

    private val all: Map<Char, List<Stroke>> = mapOf(
        'A' to listOf(line(190, 50, 80, 400), line(190, 50, 300, 400), line(117, 283, 263, 283)),
        'B' to listOf(
            line(105, 55, 105, 395),
            line(105, 55, 185, 55) + arc(185, 135, 80, -90, 90) + line(185, 215, 105, 215),
            line(105, 215, 190, 215) + arc(190, 305, 90, -90, 90) + line(190, 395, 105, 395)
        ),
        'C' to listOf(arc(195, 225, 135, -45, -315)),
        'D' to listOf(
            line(100, T, 100, B),
            line(100, T, 150, T) + oval(150, M, 125, 170, -90, 90) + line(150, B, 100, B)
        ),
        'E' to listOf(line(105, T, 105, B), line(105, T, 270, T), line(105, M, 245, M), line(105, B, 270, B)),
        'F' to listOf(line(105, T, 105, B), line(105, T, 270, T), line(105, M, 245, M)),
        'G' to listOf(
            oval(195, M, 125, 170, -40, -320),
            line(205, 250, 300, 250) + line(300, 250, 300, 360)
        ),
        'H' to listOf(line(90, T, 90, B), line(250, T, 250, B), line(90, M, 250, M)),
        'I' to listOf(line(180, T, 180, B), line(110, T, 250, T), line(110, B, 250, B)),
        'J' to listOf(line(240, T, 240, 300) + oval(160, 300, 80, 95, 0, 180)),
        'K' to listOf(line(105, T, 105, B), line(275, T, 105, 255), line(170, 190, 280, B)),
        'L' to listOf(line(110, T, 110, B) + line(110, B, 270, B)),
        'M' to listOf(
            line(75, T, 75, B),
            line(75, T, 165, 280) + line(165, 280, 255, T),
            line(255, T, 255, B)
        ),
        'N' to listOf(line(90, T, 90, B), line(90, T, 250, B), line(250, B, 250, T)),
        'O' to listOf(oval(185, M, 125, 170, -90, -450)),
        'P' to listOf(
            line(105, T, 105, B),
            line(105, T, 170, T) + oval(170, 140, 95, 85, -90, 90) + line(170, M, 105, M)
        ),
        'Q' to listOf(oval(180, M, 125, 170, -90, -450), line(210, 290, 300, 405)),
        'R' to listOf(
            line(105, T, 105, B),
            line(105, T, 170, T) + oval(170, 140, 95, 85, -90, 90) + line(170, M, 105, M),
            line(165, M, 275, B)
        ),
        'S' to listOf(oval(185, 140, 90, 85, -20, -270) + oval(185, 310, 95, 85, -90, 150)),
        'T' to listOf(line(80, T, 280, T), line(180, T, 180, B)),
        'U' to listOf(
            line(90, T, 90, 270) + oval(180, 270, 90, 125, 180, 0) + line(270, 270, 270, T)
        ),
        'V' to listOf(line(80, T, 180, B) + line(180, B, 280, T)),
        'W' to listOf(
            line(60, T, 117, B) + line(117, B, 180, 165) + line(180, 165, 243, B) + line(243, B, 300, T)
        ),
        'X' to listOf(line(95, T, 265, B), line(265, T, 95, B)),
        'Y' to listOf(line(95, T, 180, M), line(265, T, 180, M) + line(180, M, 180, B)),
        'Z' to listOf(line(95, T, 265, T) + line(265, T, 95, B) + line(95, B, 265, B)),

        'a' to listOf(oval(170, Y, 72, 80, -10, -370), line(245, X, 245, BASE)),
        'b' to listOf(line(110, A, 110, BASE), oval(185, Y, 75, 80, 180, 540)),
        'c' to listOf(oval(185, Y, 75, 80, -40, -320)),
        'd' to listOf(oval(170, Y, 75, 80, -10, -370), line(245, A, 245, BASE)),
        'e' to listOf(line(110, Y, 260, Y) + oval(185, Y, 75, 80, 0, -320)),
        'f' to listOf(
            oval(220, 95, 55, 50, -30, -180) + line(165, 95, 165, BASE),
            line(110, X, 240, X)
        ),
        'g' to listOf(
            oval(170, Y, 72, 80, -10, -370),
            line(242, X, 242, 370) + oval(170, 370, 72, 50, 0, 160)
        ),
        'h' to listOf(
            line(110, A, 110, BASE),
            oval(180, 245, 70, 72, 180, 360) + line(250, 245, 250, BASE)
        ),
        'i' to listOf(line(180, X, 180, BASE), dot(180, 98)),
        'j' to listOf(line(205, X, 205, 370) + oval(145, 370, 60, 50, 0, 160), dot(205, 98)),
        'k' to listOf(line(110, A, 110, BASE), line(250, X, 110, 270), line(160, 236, 255, BASE)),
        'l' to listOf(line(180, A, 180, BASE)),
        'm' to listOf(
            line(80, X, 80, BASE),
            oval(130, 235, 50, 62, 180, 360) + line(180, 235, 180, BASE),
            oval(230, 235, 50, 62, 180, 360) + line(280, 235, 280, BASE)
        ),
        'n' to listOf(
            line(110, X, 110, BASE),
            oval(180, 245, 70, 72, 180, 360) + line(250, 245, 250, BASE)
        ),
        'o' to listOf(oval(180, Y, 75, 80, -90, -450)),
        'p' to listOf(line(110, X, 110, D), oval(185, Y, 75, 80, 180, 540)),
        'q' to listOf(oval(170, Y, 75, 80, -10, -370), line(245, X, 245, D)),
        'r' to listOf(line(120, X, 120, BASE), oval(185, 245, 65, 72, 180, 305)),
        's' to listOf(oval(180, 210, 62, 40, -20, -270) + oval(180, 290, 68, 40, -90, 150)),
        't' to listOf(
            line(170, 80, 170, 295) + oval(205, 295, 35, 35, 180, 40),
            line(115, X, 235, X)
        ),
        'u' to listOf(
            line(110, X, 110, 260) + oval(180, 260, 70, 70, 180, 0) + line(250, 260, 250, X),
            line(250, X, 250, BASE)
        ),
        'v' to listOf(line(100, X, 180, BASE) + line(180, BASE, 260, X)),
        'w' to listOf(
            line(65, X, 115, BASE) + line(115, BASE, 180, 215) + line(180, 215, 245, BASE) +
                line(245, BASE, 295, X)
        ),
        'x' to listOf(line(110, X, 250, BASE), line(250, X, 110, BASE)),
        'y' to listOf(line(110, X, 170, BASE), line(255, X, 120, D)),
        'z' to listOf(line(110, X, 250, X) + line(250, X, 110, BASE) + line(110, BASE, 250, BASE))
    )
}
