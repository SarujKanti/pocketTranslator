package com.skd.dictionary.utils

import android.content.Context

/**
 * The colour game of one story or rhyme: [drawing] from drawings.txt, its main colour when that is
 * not the picture's own, and what to call it. [level] is "nursery", "lkg" or "ukg".
 */
data class ColourTask(val level: String, val slug: String, val drawing: String, val colour: String?, val thing: String?) {
    /** Nursery colours the picture in freely; LKG and UKG colour it to match the coloured one. */
    val free: Boolean get() = level == "nursery"

    /** The ask of the colour game. */
    fun ask(thing: String) = if (free) ColourLines.askFree(thing) else ColourLines.askPaint(thing)

    /** The picture as this story or rhyme shows it. */
    fun spec(all: Map<String, DrawingSpec>): DrawingSpec? {
        val base = all[drawing] ?: return null
        val coloured = base.withMain(colour)
        return if (thing.isNullOrEmpty()) coloured else coloured.copy(thing = thing)
    }
}

/** assets/read/en/colour/plan.txt: the colour game of each Nursery, LKG and UKG story and rhyme. */
object ColourPlan {

    const val FILE = "read/en/colour/plan.txt"

    @Volatile private var cache: Map<String, ColourTask>? = null

    fun all(context: Context): Map<String, ColourTask> = cache ?: synchronized(this) {
        cache ?: try {
            parse(context.assets.open(FILE).bufferedReader().use { it.readText() }).associateBy { it.slug }
        } catch (e: Exception) {
            emptyMap()
        }.also { cache = it }
    }

    fun of(context: Context, slug: String): ColourTask? = all(context)[slug]

    fun parse(text: String): List<ColourTask> {
        var level = ""
        val out = mutableListOf<ColourTask>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                level = line.trim('[', ']').trim()
                continue
            }
            val cells = line.split("|").map { it.trim() }
            if (cells.size < 2) continue
            out += ColourTask(
                level, cells[0], cells[1],
                cells.getOrNull(2)?.takeIf { it.isNotEmpty() && it != "-" },
                cells.getOrNull(3)?.takeIf { it.isNotEmpty() },
            )
        }
        return out
    }
}
