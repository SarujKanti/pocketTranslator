package com.skd.dictionary

import com.skd.dictionary.fragment.HomePlace
import com.skd.dictionary.utils.DayPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DayPlanTest {

    @Test
    fun everyDayOfTheWeekHasItsOwnSubject() {
        val week = (Calendar.SUNDAY..Calendar.SATURDAY).map { DayPlan.of(it) }
        assertEquals(7, week.map { it.place }.distinct().size)
        assertEquals(7, week.map { it.name }.distinct().size)
        assertEquals(HomePlace.ENGLISH, DayPlan.of(Calendar.MONDAY).place)
        // Each day has something to show in its circle
        assertTrue(week.all { it.pictures.isNotEmpty() != it.letters.isNotEmpty() })
    }
}
