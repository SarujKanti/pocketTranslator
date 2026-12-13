package com.skd.dictionary

import com.skd.dictionary.utils.SplashTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplashTimelineTest {

    private val moments = 0..SplashTimeline.DURATION

    @Test
    fun theEyesStartAndEndOpen() {
        assertEquals(0f, SplashTimeline.eyesClosed(0), 0f)
        assertEquals(0f, SplashTimeline.eyesClosed(SplashTimeline.DURATION), 0f)
    }

    @Test
    fun theyShutFullyThreeTimes() {
        val shutSpells = moments.map { SplashTimeline.eyesClosed(it) == 1f }
            .zipWithNext().count { (before, after) -> !before && after }
        assertEquals(3, shutSpells)
    }

    @Test
    fun theLidsStayWithinOpenAndShutAndNeverJump() {
        val values = moments.map { SplashTimeline.eyesClosed(it) }
        assertTrue(values.all { it in 0f..1f })
        assertTrue(values.zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 0.02f })
    }

    @Test
    fun progressRunsFromNothingToDone() {
        assertEquals(0f, SplashTimeline.progress(100, 500, 200), 0f)
        assertEquals(0.5f, SplashTimeline.progress(600, 500, 200), 0.001f)
        assertEquals(1f, SplashTimeline.progress(900, 500, 200), 0f)
    }
}
