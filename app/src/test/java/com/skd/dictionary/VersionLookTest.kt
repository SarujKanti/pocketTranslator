package com.skd.dictionary

import com.skd.dictionary.utils.VersionLook
import org.junit.Assert.assertEquals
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

}
