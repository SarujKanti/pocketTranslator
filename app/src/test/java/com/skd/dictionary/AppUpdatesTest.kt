package com.skd.dictionary

import com.google.android.play.core.install.model.UpdateAvailability
import com.skd.dictionary.utils.AppUpdates.Companion.shouldTell
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdatesTest {

    @Test
    fun tellsWhenPlayHasANewerVersion() {
        assertTrue(shouldTell(UpdateAvailability.UPDATE_AVAILABLE, answered = false))
    }

    @Test
    fun staysQuietOnceAnsweredOrWithNothingNewer() {
        assertFalse(shouldTell(UpdateAvailability.UPDATE_AVAILABLE, answered = true))
        assertFalse(shouldTell(UpdateAvailability.UPDATE_NOT_AVAILABLE, answered = false))
        assertFalse(shouldTell(UpdateAvailability.UNKNOWN, answered = false))
    }
}
