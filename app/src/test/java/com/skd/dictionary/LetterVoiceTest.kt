package com.skd.dictionary

import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.ClipPlayer
import org.junit.Assert.assertEquals
import org.junit.Test

/** The letter recordings are named by tools/indic_audio/letter_lines.py; these names must match the app's. */
class LetterVoiceTest {

    @Test
    fun recordingNamesMatchTheTool() {
        assertEquals("uea5a10dbbce9bb9d", ClipPlayer.slug("अ"))
        assertEquals("u011cc969686a8d57", ClipPlayer.slug("अ से अजगर"))
        assertEquals("u34afe87afa62f621", ClipPlayer.slug("అ అంటే అమ్మ"))
    }

    @Test
    fun teluguLettersAreSaidTheSchoolWay() {
        val telugu = Alphabets.all.first { it.name == "Telugu" }
        val first = telugu.groups[0].letters[0]
        assertEquals(listOf("అ", "అ అంటే అమ్మ"), telugu.sayings(first).take(2))
    }
}
