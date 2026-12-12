package com.skd.dictionary.utils

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Measures how much of a letter's shape a child has coloured in.
 *
 * The letter is a grid of cells. Each brush dab marks the letter cells under it, and the
 * letter is done when [DONE_AT] of them are marked.
 *
 * @param inside tells whether the cell at (column, row) is part of the letter
 */
class CoverageMask(
    private val columns: Int,
    private val rows: Int,
    private val cell: Float,
    inside: (column: Int, row: Int) -> Boolean
) {
    // 0 is outside the letter, 1 is letter, 2 is coloured.
    private val grid = ByteArray(columns * rows)
    private var total = 0
    private var covered = 0

    init {
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                if (inside(column, row)) {
                    grid[row * columns + column] = 1
                    total++
                }
            }
        }
    }

    /** Share of the letter coloured so far, from 0 to 1. */
    val progress get() = if (total == 0) 0f else covered.toFloat() / total

    val isDone get() = progress >= DONE_AT

    fun clear() {
        for (i in grid.indices) if (grid[i] == 2.toByte()) grid[i] = 1
        covered = 0
    }

    /** Colours the letter cells within [radius] of (x, y). Returns true if any are under the brush. */
    fun dab(x: Float, y: Float, radius: Float): Boolean {
        val c0 = max(0, floor((x - radius) / cell).toInt())
        val c1 = min(columns - 1, floor((x + radius) / cell).toInt())
        val r0 = max(0, floor((y - radius) / cell).toInt())
        val r1 = min(rows - 1, floor((y + radius) / cell).toInt())
        var touched = false
        for (row in r0..r1) {
            val dy = (row + 0.5f) * cell - y
            for (column in c0..c1) {
                val i = row * columns + column
                if (grid[i] == 0.toByte()) continue
                val dx = (column + 0.5f) * cell - x
                if (hypot(dx, dy) > radius) continue
                touched = true
                if (grid[i] == 1.toByte()) {
                    grid[i] = 2
                    covered++
                }
            }
        }
        return touched
    }

    /** Colours along a line, in small steps so a fast swipe leaves no gaps. */
    fun stroke(fromX: Float, fromY: Float, toX: Float, toY: Float, radius: Float): Boolean {
        val steps = max(1, ceil(hypot(toX - fromX, toY - fromY) / max(cell, radius / 3f)).toInt())
        var touched = false
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            if (dab(fromX + (toX - fromX) * t, fromY + (toY - fromY) * t, radius)) touched = true
        }
        return touched
    }

    companion object {
        /** The share of the letter that must be coloured. */
        const val DONE_AT = 0.85f
    }
}
