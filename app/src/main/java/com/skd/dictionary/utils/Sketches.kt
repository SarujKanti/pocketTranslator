package com.skd.dictionary.utils

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/** One piece of a [Sketch]. [clip] keeps it inside the drawing's first shape. */
data class SketchPart(val kind: String, val clip: Boolean, val argb: Int, val width: Float, val shapes: List<ShapeSpec>) {
    /** A child colours shapes and thick bands; everything else is drawn for them. */
    val paintable: Boolean get() = kind == FILL || kind == BAND

    companion object {
        const val FILL = "fill"
        const val BAND = "band"
        const val LINE = "line"
        const val SHINE = "shine"
        const val INK = "ink"
        const val DOT = "dot"
    }
}

/** A picture to colour with a finger, in a [Sketches.SIZE] box. */
data class Sketch(val name: String, val title: String, val parts: List<SketchPart>)

/**
 * Each class's colouring pictures, from assets/read/en/colour/sketch_<class>.txt. A file lists
 * each picture as "drawing name | title" and then its parts, back to front, as
 * "kind #colour width: shape; shape" with the shapes of drawings.txt (c, e, r, p, d):
 * fill (a shape to colour, width = its edge), band (a thick line to colour), line (drawn over the
 * picture), shine (coloured picture only), ink (small dark details), dot (small details).
 */
object Sketches {

    const val SIZE = 300f
    /** The file of class [level]: "nursery", "lkg" or "ukg". */
    fun file(level: String) = "read/en/colour/sketch_$level.txt"

    private val cache = ConcurrentHashMap<String, List<Sketch>>()

    fun all(context: Context, level: String): List<Sketch> = cache.getOrPut(level) {
        parse(context.assets.open(file(level)).bufferedReader().use { it.readText() })
    }

    private val PART = Regex("""(\w+)(\+clip)? #([0-9A-Fa-f]{6}) ([0-9.]+): (.+)""")

    fun parse(text: String): List<Sketch> {
        val out = mutableListOf<Sketch>()
        var parts = mutableListOf<SketchPart>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("drawing ")) {
                val cells = line.removePrefix("drawing ").split("|").map { it.trim() }
                parts = mutableListOf()
                out += Sketch(cells[0], cells[1], parts)
                continue
            }
            val (kind, clip, colour, width, shapes) = requireNotNull(PART.matchEntire(line)) { line }.destructured
            parts += SketchPart(
                kind, clip.isNotEmpty(), colour.toInt(16) or 0xFF000000.toInt(), width.toFloat(),
                shapes.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map(Drawings::shape),
            )
        }
        return out
    }
}

/**
 * How much of a picture has been coloured: a grid of [side] x [side] spots over the box, each
 * [step] apart. [owners] has the part showing at each spot (-1 for none) and [counted] says which
 * parts must be coloured for the picture to be finished.
 */
class SketchCoverage(private val side: Int, private val step: Float, private val owners: IntArray, private val counted: BooleanArray) {

    private val painted = BooleanArray(owners.size)

    /** Calls [hit] with each spot within [r] of the point. */
    private inline fun near(x: Float, y: Float, r: Float, hit: (spot: Int, distance: Float) -> Unit) {
        val fromX = ((x - r) / step).toInt().coerceAtLeast(0)
        val toX = ((x + r) / step).toInt().coerceAtMost(side - 1)
        val fromY = ((y - r) / step).toInt().coerceAtLeast(0)
        val toY = ((y + r) / step).toInt().coerceAtMost(side - 1)
        for (row in fromY..toY) for (column in fromX..toX) {
            val dx = (column + 0.5f) * step - x
            val dy = (row + 0.5f) * step - y
            val d = dx * dx + dy * dy
            if (d <= r * r) hit(row * side + column, d)
        }
    }

    /** The part under the finger, or else the closest one it reaches; -1 when there is none. */
    fun partAt(x: Float, y: Float, r: Float): Int {
        var best = -1
        var closest = Float.MAX_VALUE
        near(x, y, r) { spot, distance ->
            if (owners[spot] >= 0 && distance < closest) {
                closest = distance
                best = owners[spot]
            }
        }
        return best
    }

    fun paint(x: Float, y: Float, r: Float, takes: (part: Int) -> Boolean) =
        near(x, y, r) { spot, _ -> if (owners[spot] >= 0 && takes(owners[spot])) painted[spot] = true }

    fun erase(x: Float, y: Float, r: Float) = near(x, y, r) { spot, _ -> painted[spot] = false }

    fun clear() = painted.fill(false)

    /** The share of the spots to colour that are coloured, 0 to 1. */
    fun share(): Float {
        var all = 0
        var done = 0
        owners.forEachIndexed { spot, part ->
            if (part >= 0 && counted[part]) {
                all++
                if (painted[spot]) done++
            }
        }
        return if (all == 0) 0f else done.toFloat() / all
    }

    /** The first part still mostly white, or -1. */
    fun unfinished(): Int = counted.indices.firstOrNull { part ->
        if (!counted[part]) return@firstOrNull false
        val spots = owners.indices.filter { owners[it] == part }
        spots.isNotEmpty() && spots.count { painted[it] } < spots.size / 2
    } ?: -1
}
