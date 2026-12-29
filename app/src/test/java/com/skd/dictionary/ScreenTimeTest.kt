package com.skd.dictionary

import com.skd.dictionary.utils.ScreenTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTimeTest {

    @Test
    fun noLimitNeverEnds() {
        assertFalse(ScreenTime.over(0, 100_000, 0))
    }

    @Test
    fun endsWhenTheMinutesAreUsed() {
        assertFalse(ScreenTime.over(15, 15 * 60 - 1L, 0))
        assertTrue(ScreenTime.over(15, 15 * 60L, 0))
    }

    @Test
    fun extraTimeCarriesOn() {
        assertFalse(ScreenTime.over(15, 20 * 60L, 15 * 60L))
        assertTrue(ScreenTime.over(15, 30 * 60L, 15 * 60L))
    }
}
