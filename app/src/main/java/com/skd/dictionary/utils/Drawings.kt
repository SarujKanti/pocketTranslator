package com.skd.dictionary.utils

import android.content.Context
import android.graphics.Matrix
import android.graphics.Path
import android.graphics.RectF

/** The colours of the colour games, each with the word that is said and shown for it. */
object Palette {
    val COLOURS: Map<String, Int> = linkedMapOf(
        "red" to 0xFFE53935.toInt(),
        "orange" to 0xFFFB8C00.toInt(),
        "yellow" to 0xFFFDD835.toInt(),
        "green" to 0xFF43A047.toInt(),
        "blue" to 0xFF1E88E5.toInt(),
        "purple" to 0xFF8E24AA.toInt(),
        "pink" to 0xFFF48FB1.toInt(),
        "brown" to 0xFF8D6E63.toInt(),
        "black" to 0xFF303030.toInt(),
        "white" to 0xFFFFFFFF.toInt(),
        "grey" to 0xFF9E9E9E.toInt(),
    )

    /** The colours Nursery learns first: the ones the pre-school syllabus names. */
    val FIRST = listOf("red", "blue", "yellow", "green", "black", "white", "brown", "orange", "pink")

    fun of(name: String): Int = COLOURS[name] ?: 0xFF9E9E9E.toInt()

    /** Light colours need a dark outline and dark text on them. */
    fun isLight(name: String) = name in listOf("yellow", "white", "pink", "orange")
}

/** One shape of a drawing part, as written in drawings.txt. */
data class ShapeSpec(val kind: Char, val numbers: List<Float>, val data: String = "")

/**
 * One part of a drawing. [kind] is [PAINT] (the child colours it [colour]), [FIXED] (already
 * coloured), [INK] (small dark details) or [LINE] (dark lines, not filled).
 */
data class PartSpec(val kind: String, val colour: String, val shapes: List<ShapeSpec>) {
    companion object {
        const val PAINT = "paint"
        const val FIXED = "fixed"
        const val INK = "ink"
        const val LINE = "line"
    }
}

/** A colouring picture: [name] as in the files, [thing] as it is said ("teddy bear"). */
data class DrawingSpec(val name: String, val thing: String, val parts: List<PartSpec>) {
    /** The parts the child colours, in drawing order. */
    val paintParts: List<PartSpec> get() = parts.filter { it.kind == PartSpec.PAINT && it.colour != "white" }

    /** The picture's main colour: the colour of its first part to colour. */
    val mainColour: String get() = parts.first { it.kind == PartSpec.PAINT }.colour

    /** The same picture with its main part in [colour] ("sheep black"). */
    fun withMain(colour: String?): DrawingSpec {
        if (colour.isNullOrEmpty()) return this
        val first = parts.indexOfFirst { it.kind == PartSpec.PAINT }
        return copy(parts = parts.mapIndexed { i, p -> if (i == first) p.copy(colour = colour) else p })
    }
}

/**
 * The colouring pictures of assets/read/en/colour/drawings.txt, drawn in a 200 x 200 box, and the
 * Android paths that draw them.
 */
object Drawings {

    const val SIZE = 200f
    const val FILE = "read/en/colour/drawings.txt"

    @Volatile private var cache: Map<String, DrawingSpec>? = null

    fun all(context: Context): Map<String, DrawingSpec> = cache ?: synchronized(this) {
        cache ?: parse(context.assets.open(FILE).bufferedReader().use { it.readText() })
            .associateBy { it.name }.also { cache = it }
    }

    fun get(context: Context, name: String): DrawingSpec? = all(context)[name]

    fun parse(text: String): List<DrawingSpec> {
        val out = mutableListOf<DrawingSpec>()
        var name = ""
        var thing = ""
        var parts = mutableListOf<PartSpec>()
        fun close() {
            if (name.isNotEmpty() && parts.isNotEmpty()) out += DrawingSpec(name, thing, parts)
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("drawing ")) {
                close()
                val cells = line.removePrefix("drawing ").split("|").map { it.trim() }
                name = cells[0]
                thing = cells.getOrElse(1) { cells[0] }
                parts = mutableListOf()
                continue
            }
            val key = line.substringBefore(':').trim()
            val shapes = line.substringAfter(':').split(';').map { it.trim() }.filter { it.isNotEmpty() }.map(::shape)
            val words = key.split(' ').filter { it.isNotBlank() }
            parts += when {
                key == PartSpec.INK -> PartSpec(PartSpec.INK, "", shapes)
                key == PartSpec.LINE -> PartSpec(PartSpec.LINE, "", shapes)
                words.first() == PartSpec.FIXED -> PartSpec(PartSpec.FIXED, words.last(), shapes)
                else -> PartSpec(PartSpec.PAINT, key, shapes)
            }
        }
        close()
        return out
    }

    internal fun shape(text: String): ShapeSpec {
        val kind = text[0]
        return if (kind == 'd') ShapeSpec('d', emptyList(), text.substring(1).trim())
        else ShapeSpec(kind, text.substring(1).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.map { it.toFloat() })
    }

    /** The path of a part, in the 200 x 200 box. */
    fun path(part: PartSpec): Path {
        val path = Path()
        for (s in part.shapes) {
            val n = s.numbers
            when (s.kind) {
                'c' -> path.addCircle(n[0], n[1], n[2], Path.Direction.CW)
                'e' -> {
                    val oval = Path().apply { addOval(RectF(n[0] - n[2], n[1] - n[3], n[0] + n[2], n[1] + n[3]), Path.Direction.CW) }
                    if (n.size > 4 && n[4] != 0f) oval.transform(Matrix().apply { setRotate(n[4], n[0], n[1]) })
                    path.addPath(oval)
                }
                'r' -> {
                    val r = n.getOrElse(4) { 0f }
                    path.addRoundRect(RectF(n[0], n[1], n[0] + n[2], n[1] + n[3]), r, r, Path.Direction.CW)
                }
                'p' -> {
                    path.moveTo(n[0], n[1])
                    var i = 2
                    while (i + 1 < n.size) {
                        path.lineTo(n[i], n[i + 1])
                        i += 2
                    }
                    path.close()
                }
                'd' -> path.addPath(svgPath(s.data))
            }
        }
        return path
    }

    /** The numbers of SVG path data, with the command letters ("M", "C", "Q", "L", "Z") among them. */
    fun tokens(data: String): List<String> =
        Regex("[MLCQZmlcqz]|-?[0-9]*\\.?[0-9]+").findAll(data).map { it.value }.toList()

    /** A path from SVG path data that uses absolute M, L, C, Q and Z, as drawings.txt does. */
    private fun svgPath(data: String): Path {
        val path = Path()
        val t = tokens(data)
        var i = 0
        var command = 'M'
        fun num() = t[i++].toFloat()
        while (i < t.size) {
            val tok = t[i]
            if (tok.length == 1 && tok[0].isLetter()) {
                command = tok[0].uppercaseChar()
                i++
                if (command == 'Z') {
                    path.close()
                    continue
                }
            }
            when (command) {
                'M' -> {
                    path.moveTo(num(), num())
                    command = 'L'
                }
                'L' -> path.lineTo(num(), num())
                'C' -> path.cubicTo(num(), num(), num(), num(), num(), num())
                'Q' -> path.quadTo(num(), num(), num(), num())
                else -> i++
            }
        }
        return path
    }
}
