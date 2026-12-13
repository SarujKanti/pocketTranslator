package com.skd.dictionary.utils

/**
 * One part of a reading: a sentence of a story, a line of a poem, or the title.
 * [startMs]..[endMs] is where it is heard; [from]..[to] are its characters in the text,
 * or -1 for the title, which is not in the text.
 */
data class SpokenPart(val startMs: Int, val endMs: Int, val from: Int, val to: Int) {
    val isTitle: Boolean get() = from < 0
}

/**
 * Where each part of a story or poem is heard. A recorded reading comes with a ".timing" file
 * made by tools/read_aloud/make_audio.py, one part per line: "startMs endMs from to".
 */
object ReadAloudTiming {

    fun parse(timing: String): List<SpokenPart> = timing.lineSequence()
        .mapNotNull { line ->
            val numbers = line.trim().split(Regex("\\s+")).mapNotNull { it.toIntOrNull() }
            if (numbers.size == 4) SpokenPart(numbers[0], numbers[1], numbers[2], numbers[3]) else null
        }
        .toList()

    /** The part heard at [positionMs]; in a pause, the one just read. -1 before the first. */
    fun partAt(parts: List<SpokenPart>, positionMs: Int): Int =
        parts.indexOfLast { it.startMs <= positionMs }

    /**
     * The parts to read with the phone's own voice, for a text that has no recording:
     * each line of a poem, or each sentence of a story. A quote stays with the words after it,
     * so "Who is that?" roared the troll. is one sentence. Ends are exclusive.
     */
    fun split(text: String, poem: Boolean): List<IntRange> {
        val parts = mutableListOf<IntRange>()
        if (poem) {
            Regex("[^\\n]+").findAll(text).forEach { line ->
                val words = line.value.trim()
                if (words.isNotEmpty()) {
                    val start = line.range.first + line.value.indexOf(words)
                    parts += start until start + words.length
                }
            }
            return parts
        }
        Regex("[^.!?\\n]*[.!?]+[\"”]?|[^.!?\\n]+").findAll(text).forEach { match ->
            val words = match.value.trim()
            if (words.isEmpty()) return@forEach
            val start = match.range.first + match.value.indexOf(words)
            val end = start + words.length
            val last = parts.lastOrNull()
            val sameParagraph = last != null && '\n' !in text.substring(last.last + 1, start)
            if (last != null && sameParagraph && (words[0].isLowerCase() || words[0] == ',')) {
                parts[parts.lastIndex] = last.first until end
            } else {
                parts += start until end
            }
        }
        return parts
    }
}
