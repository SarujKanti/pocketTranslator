package com.skd.dictionary.utils

/**
 * Something for the child to do on a story page or at the end of a story.
 * [kind] is one of [ACT] (do an action, then tap "I did it"), [FIND] (tap [picture] on the page's
 * picture, among [answers], the pictures that are not it), [COUNT] (tap each of [count]
 * [picture]s to count them), or [PICK] (choose an answer; the first of [answers] is right).
 */
data class BookActivity(
    val kind: String,
    val prompt: String,
    val picture: String = "",
    val answers: List<String> = emptyList(),
    val count: Int = 0,
) {
    companion object {
        const val ACT = "act"
        const val FIND = "find"
        const val COUNT = "count"
        const val PICK = "pick"
        /** The story's colour game (see ColourPlan), added to its last page by the app. */
        const val COLOUR = "colour"
    }
}

/** A page of a story book: paragraphs [first] to [last] (from 1), and what to do after them. */
data class BookPage(val first: Int, val last: Int, val scene: String, val activities: List<BookActivity>)

/**
 * How a story is laid out as a picture book, from assets/read/en/book/<name>.txt: [look] is how
 * its characters and place look (for drawing its pictures), [sound] the soft sound behind its
 * pages, then its pages, and the questions at the end ([quiz]).
 */
data class StoryBookPlan(
    val look: String,
    val sound: String,
    val pages: List<BookPage>,
    val quiz: List<BookActivity>,
)

object StoryBooks {

    /**
     * Reads a book file. Lines are "look: ...", "sound: ...", "page 3-4: scene", then any of
     * "act: prompt | 🦁", "find: prompt | 🐭 | 🐸 🐞", "count: prompt | 🍎 | 4",
     * "pick: question | right | wrong | wrong" after the page they belong to, and
     * "quiz: question | right | wrong | wrong" for the end.
     */
    fun parse(text: String): StoryBookPlan {
        var look = ""
        var sound = ""
        val pages = mutableListOf<BookPage>()
        val quiz = mutableListOf<BookActivity>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val key = line.substringBefore(':').trim()
            val value = line.substringAfter(':', "").trim()
            val cells = value.split('|').map { it.trim() }
            when {
                key == "look" -> look = value
                key == "sound" -> sound = value
                key.startsWith("page ") -> {
                    val range = key.removePrefix("page ").trim()
                    val first = range.substringBefore('-').toInt()
                    val last = range.substringAfter('-', range).toInt()
                    pages += BookPage(first, last, value, emptyList())
                }
                key == "quiz" -> quiz += BookActivity(BookActivity.PICK, cells[0], answers = cells.drop(1))
                key in KINDS -> {
                    val activity = when (key) {
                        BookActivity.ACT -> BookActivity(key, cells[0], cells.getOrElse(1) { "" })
                        BookActivity.FIND -> BookActivity(
                            key, cells[0], cells[1], cells.getOrElse(2) { "" }.split(' ').filter { it.isNotBlank() }
                        )
                        BookActivity.COUNT -> BookActivity(key, cells[0], cells[1], count = cells[2].toInt())
                        else -> BookActivity(key, cells[0], answers = cells.drop(1))
                    }
                    val page = pages.removeLastOrNull() ?: continue
                    pages += page.copy(activities = page.activities + activity)
                }
            }
        }
        return StoryBookPlan(look, sound, pages, quiz)
    }

    /** Where each paragraph of [words] is: paragraphs are split by empty lines. */
    fun paragraphs(words: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = -1
        var i = 0
        var lastText = -1
        while (i <= words.length) {
            val atBreak = i == words.length || (words[i] == '\n' && words.indexOf('\n', i + 1).let { n ->
                n != -1 && words.substring(i + 1, n).isBlank()
            })
            if (i < words.length && !words[i].isWhitespace()) {
                if (start == -1) start = i
                lastText = i
            }
            if (atBreak && start != -1) {
                out += start..lastText
                start = -1
            }
            i++
        }
        return out
    }

    /** The character range of each page of [plan] in [words]. */
    fun pageRanges(plan: StoryBookPlan, words: String): List<IntRange> {
        val paragraphs = paragraphs(words)
        return plan.pages.map { page ->
            val from = paragraphs.getOrNull(page.first - 1)?.first ?: 0
            val to = paragraphs.getOrNull(page.last - 1)?.last ?: (words.length - 1)
            from..to
        }
    }

    /** The page whose text holds character [offset], or -1. */
    fun pageAt(ranges: List<IntRange>, offset: Int): Int {
        if (offset < 0) return -1
        ranges.forEachIndexed { i, r -> if (offset <= r.last) return i.coerceAtLeast(0) }
        return ranges.lastIndex
    }

    private val KINDS = setOf(BookActivity.ACT, BookActivity.FIND, BookActivity.COUNT, BookActivity.PICK)
}
