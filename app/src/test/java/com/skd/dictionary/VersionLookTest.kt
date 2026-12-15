package com.skd.dictionary

import com.skd.dictionary.utils.ScreenScale
import com.skd.dictionary.utils.VersionLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionLookTest {
    @Test
    fun eachAndroidVersionGetsItsOwnLook() {
        assertEquals(VersionLook.Tier.PLAIN, VersionLook.tierFor(24))
        assertEquals(VersionLook.Tier.PLAIN, VersionLook.tierFor(30))
        assertEquals(VersionLook.Tier.MATERIAL_YOU, VersionLook.tierFor(31))
        assertEquals(VersionLook.Tier.MATERIAL_YOU, VersionLook.tierFor(35))
        assertEquals(VersionLook.Tier.GLASS, VersionLook.tierFor(36))
        assertEquals(VersionLook.Tier.GLASS, VersionLook.tierFor(37))
    }

    @Test
    fun onlyBigTabletsAreDrawnLarger() {
        assertEquals(1f, ScreenScale.scaleFor(360), 0f)
        assertEquals(1f, ScreenScale.scaleFor(600), 0f)
        assertTrue(ScreenScale.scaleFor(800) in 1.2f..1.3f)
        assertEquals(1.3f, ScreenScale.scaleFor(1200), 0f)
        // Still counts as a tablet after scaling.
        assertTrue(800 / ScreenScale.scaleFor(800) >= 600)
    }
}
