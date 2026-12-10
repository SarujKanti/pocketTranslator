package com.skd.dictionary

import com.skd.dictionary.utils.TextRules
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTest {

    @Test
    fun englishInputKeepsPunctuationAndDropsOtherScripts() {
        assertEquals("Hi, it's 5 o'clock! 😀\n", TextRules.keepEnglish("Hi, it's 5 o'clock! 😀\n"))
        assertEquals("café  ok", TextRules.keepEnglish("café नमस्ते ok"))
    }
}
