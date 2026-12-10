package com.skd.dictionary

import com.skd.dictionary.utils.LanguageConstants
import com.skd.dictionary.utils.TextRules
import com.skd.dictionary.utils.TranslationLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {

    private val english = TranslationLanguages.english
    private val hindi = TranslationLanguages.named("Hindi")

    @Test
    fun offersEnglishAndEveryIndianLanguage() {
        assertEquals(
            listOf("English") + LanguageConstants.indianLanguages.keys,
            TranslationLanguages.all.map { it.name }
        )
        assertEquals("hi-IN", hindi.locale.toLanguageTag())
        assertEquals(english, TranslationLanguages.named("Klingon"))
    }

    @Test
    fun englishInputKeepsPunctuationAndDropsOtherScripts() {
        assertEquals("Hi, it's 5 o'clock! 😀\n", TextRules.keepEnglish("Hi, it's 5 o'clock! 😀\n"))
        assertEquals("café  ok", TextRules.keepEnglish("café नमस्ते ok"))
    }

    @Test
    fun onlySingleWordsAreLookedUp() {
        assertEquals("Water", TextRules.dictionaryWord(" Water. "))
        assertEquals("mother-in-law", TextRules.dictionaryWord("mother-in-law"))
        assertNull(TextRules.dictionaryWord("good morning"))
        assertNull(TextRules.dictionaryWord("42"))
    }
}
