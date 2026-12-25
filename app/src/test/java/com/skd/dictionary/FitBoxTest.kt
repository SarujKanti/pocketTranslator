package com.skd.dictionary

import com.skd.dictionary.view.FitBox
import org.junit.Assert.assertEquals
import org.junit.Test

class FitBoxTest {
    @Test
    fun `content that fits is not shrunk`() {
        assertEquals(1f, FitBox.scaleFor(300, 400, 360, 600), 0.0001f)
    }

    @Test
    fun `content too tall is shrunk to the room's height`() {
        assertEquals(0.5f, FitBox.scaleFor(300, 1200, 360, 600), 0.0001f)
    }

    @Test
    fun `content too wide is shrunk to the room's width`() {
        assertEquals(0.5f, FitBox.scaleFor(720, 300, 360, 600), 0.0001f)
    }

    @Test
    fun `empty content is left alone`() {
        assertEquals(1f, FitBox.scaleFor(0, 0, 360, 600), 0.0001f)
    }

    @Test
    fun growsOnATabletButNeverPastTheRoom() {
        assertEquals(1.5f, FitBox.scaleFor(300, 400, 600, 800, 1.5f), 0.0001f)
        assertEquals(1.25f, FitBox.scaleFor(300, 400, 600, 500, 1.5f), 0.0001f)
    }
}
