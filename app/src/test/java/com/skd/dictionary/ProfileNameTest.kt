package com.skd.dictionary

import com.skd.dictionary.utils.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileNameTest {

    @Test
    fun `a mail address reads as a name`() {
        assertEquals("Priya Sharma", Profile.nameFromEmail("priya.sharma92@gmail.com"))
        assertEquals("Asha", Profile.nameFromEmail("asha2278@gmail.com"))
        assertEquals("Ravi Kumar", Profile.nameFromEmail("ravi_kumar+school@gmail.com"))
    }

    @Test
    fun `an address of only numbers gives no name`() {
        assertNull(Profile.nameFromEmail("9876543210@gmail.com"))
    }
}
