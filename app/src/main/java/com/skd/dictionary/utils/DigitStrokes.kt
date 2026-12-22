package com.skd.dictionary.utils

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The digits 0 to 9 as lines to write, the way Indian pre-schools teach them: 1 with its little
 * flag, 4 open at the top (down and across, then the long line from the top), 5 down and round with its flag last. Each digit is in a [WIDTH] x
 * [HEIGHT] box; a line is points from where the pencil starts to where it lifts.
 */
object DigitStrokes {

    const val WIDTH = 100f
    const val HEIGHT = 140f
    private const val STEP = 3f

    fun of(digit: Char): List<List<Pt>> = all[digit] ?: emptyList()

    private fun line(vararg xy: Int): List<Pt> {
        val out = mutableListOf<Pt>()
        for (k in 0 until xy.size / 2 - 1) {
            val x1 = xy[2 * k].toFloat(); val y1 = xy[2 * k + 1].toFloat()
            val x2 = xy[2 * k + 2].toFloat(); val y2 = xy[2 * k + 3].toFloat()
            val n = max(1, (hypot(x2 - x1, y2 - y1) / STEP).roundToInt())
            for (i in (if (out.isEmpty()) 0 else 1)..n) out += Pt(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n)
        }
        return out
    }

    /** Part of an oval; angles in degrees, 0 is right and 90 is down. */
    private fun arc(cx: Int, cy: Int, rx: Int, ry: Int, from: Int, to: Int): List<Pt> {
        val n = max(1, (abs(to - from) * PI * ((rx + ry) / 2.0) / 180.0 / STEP).roundToInt())
        return List(n + 1) {
            val a = (from + (to - from).toDouble() * it / n) * PI / 180.0
            Pt((cx + rx * cos(a)).toFloat(), (cy + ry * sin(a)).toFloat())
        }
    }

    private fun join(vararg parts: List<Pt>): List<Pt> {
        val out = mutableListOf<Pt>()
        for (p in parts) out += if (out.isEmpty()) p else p.drop(1)
        return out
    }

    private val all: Map<Char, List<List<Pt>>> = mapOf(
        '0' to listOf(arc(50, 70, 32, 56, -90, -450)),
        '1' to listOf(line(30, 32, 52, 12, 52, 130)),
        '2' to listOf(join(arc(50, 44, 30, 30, 200, 375), line(79, 52, 18, 128, 84, 128))),
        '3' to listOf(join(arc(48, 40, 28, 26, 205, 450), arc(48, 96, 32, 32, 270, 510))),
        '4' to listOf(line(30, 12, 18, 90, 86, 90), line(66, 12, 66, 130)),
        '5' to listOf(join(line(28, 14, 24, 62), arc(50, 92, 34, 34, 215, 500)), line(28, 14, 80, 14)),
        '6' to listOf(join(line(74, 16, 40, 44, 22, 84), arc(52, 98, 30, 30, 180, -180))),
        '7' to listOf(line(16, 14, 84, 14, 40, 130)),
        '8' to listOf(join(arc(50, 40, 26, 26, -90, -270), arc(50, 98, 32, 32, -90, 270), arc(50, 40, 26, 26, 90, -90))),
        '9' to listOf(join(arc(50, 42, 30, 30, -20, -380), line(78, 32, 76, 130))),
    )
}
