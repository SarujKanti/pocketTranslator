package com.skd.dictionary

import com.skd.dictionary.utils.ReportCard
import com.skd.dictionary.utils.ReportCard.Progress
import com.skd.dictionary.utils.ReportCard.Remark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportCardTest {

    @Test
    fun finishedTitlesComeFirstThenOpenedThenTheRest() {
        val list = ReportCard.titles(
            listOf("Sun", "Moon", "Star", "Rain"),
            opened = mapOf("Star" to 4, "Rain" to 3),
            finished = mapOf("Rain" to 2),
        )
        assertEquals(listOf("Rain", "Star", "Sun", "Moon"), list.map { it.title })
        assertTrue(list[0].done)
        assertFalse(list[1].done)
        assertEquals(4, list[1].opened)
    }

    @Test
    fun aTitleCanBeCompletedAnotherWay() {
        val list = ReportCard.titles(listOf("Crow", "Fox"), emptyMap(), emptyMap()) { it == "Fox" }
        assertEquals("Fox", list[0].title)
        assertTrue(list[0].done)
    }

    @Test
    fun remarksFollowHowMuchIsDone() {
        assertEquals(Remark.NOT_STARTED, Progress(0, 20).remark)
        assertEquals(Remark.STARTED, Progress(1, 20).remark)
        assertEquals(Remark.GOING_WELL, Progress(7, 20).remark)
        assertEquals(Remark.VERY_GOOD, Progress(14, 20).remark)
        assertEquals(Remark.EXCELLENT, Progress(20, 20).remark)
        assertEquals(Remark.NOT_STARTED, Progress(0, 0).remark)
    }

    @Test
    fun theOverallFigureIsTheAverageOfTheSubjects() {
        assertEquals(50, ReportCard.overall(listOf(Progress(1, 1), Progress(0, 60))))
        assertEquals(0, ReportCard.overall(emptyList()))
        assertEquals(100, Progress(9, 5).percent)
    }
}
