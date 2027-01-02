package com.skd.dictionary.utils

/** The sums behind the parents' report card. */
object ReportCard {

    /** One story or rhyme: how often it was opened, and how often heard or read to the end. */
    data class Title(val title: String, val opened: Int, val finished: Int, val done: Boolean)

    /**
     * Every title of a class's list, with the finished ones first, then those only opened, then the
     * rest in the list's own order. [alsoDone] says a title was completed some other way.
     */
    fun titles(
        all: List<String>,
        opened: Map<String, Int>,
        finished: Map<String, Int>,
        alsoDone: (String) -> Boolean = { false },
    ): List<Title> = all.map {
        val ended = finished[it] ?: 0
        Title(it, opened[it] ?: 0, ended, ended > 0 || alsoDone(it))
    }.sortedWith(compareByDescending<Title> { it.done }.thenByDescending { it.finished }.thenByDescending { it.opened })

    /** [done] of [total] of one subject. */
    data class Progress(val done: Int, val total: Int) {
        val percent: Int get() = if (total <= 0) 0 else (done.coerceIn(0, total) * 100) / total
        val remark: Remark get() = when {
            total <= 0 || done <= 0 -> Remark.NOT_STARTED
            done >= total -> Remark.EXCELLENT
            percent >= 67 -> Remark.VERY_GOOD
            percent >= 34 -> Remark.GOING_WELL
            else -> Remark.STARTED
        }
    }

    enum class Remark { NOT_STARTED, STARTED, GOING_WELL, VERY_GOOD, EXCELLENT }

    /**
     * The whole report as one figure: the average of the subjects, so a long list counts no more
     * than a short one.
     */
    fun overall(subjects: List<Progress>): Int {
        val counted = subjects.filter { it.total > 0 }
        return if (counted.isEmpty()) 0 else counted.sumOf { it.percent } / counted.size
    }
}
