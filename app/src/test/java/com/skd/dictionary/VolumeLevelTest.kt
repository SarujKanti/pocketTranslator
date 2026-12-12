package com.skd.dictionary

import com.skd.dictionary.utils.VolumeLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeLevelTest {

    @Test
    fun zeroIsMutedAndLow() {
        val level = VolumeLevel(0, 15)
        assertTrue(level.isMuted)
        assertTrue(level.isLow)
    }

    @Test
    fun aFifthOrLessIsLowButNotMuted() {
        for (step in 1..3) {
            val level = VolumeLevel(step, 15)
            assertFalse(level.isMuted)
            assertTrue("step $step", level.isLow)
        }
    }

    @Test
    fun moreThanAFifthIsFine() {
        for (step in 4..15) assertFalse("step $step", VolumeLevel(step, 15).isLow)
    }

    @Test
    fun turningUpGoesToAboutHalf() {
        assertEquals(8, VolumeLevel(0, 15).target)
        assertEquals(8, VolumeLevel(3, 15).target)
        assertEquals(5, VolumeLevel(0, 10).target)
    }

    @Test
    fun turningUpIsAlwaysLouderAndNeverPastTheTop() {
        for (max in 1..30) for (step in 0..max) {
            val target = VolumeLevel(step, max).target
            assertTrue("$step of $max", target <= max)
            if (step < max) assertTrue("$step of $max", target > step)
        }
    }

    @Test
    fun aPhoneWithNoVolumeStepsIsNotWarnedAbout() {
        assertFalse(VolumeLevel(0, 0).isLow)
    }
}
