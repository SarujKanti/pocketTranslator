package com.skd.dictionary

import com.skd.dictionary.utils.LanguageConstants
import com.skd.dictionary.utils.SavedTranslation
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.TextRules
import com.skd.dictionary.utils.TranslationLanguages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeTest {

    private val english = TranslationLanguages.english
    private val hindi = TranslationLanguages.named("Hindi")
    private val tamil = TranslationLanguages.named("Tamil")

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
    fun theTwoSidesNeverMatch() {
        assertEquals(tamil to hindi, TranslationLanguages.choose(english, hindi, tamil, true))
        assertEquals(english to tamil, TranslationLanguages.choose(english, hindi, tamil, false))
        // Picking the other side's language swaps them.
        assertEquals(hindi to english, TranslationLanguages.choose(english, hindi, hindi, true))
        assertEquals(hindi to english, TranslationLanguages.choose(english, hindi, english, false))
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

    @Test
    fun savedTranslationsSurviveStorageNewestFirstWithoutRepeats() {
        val water = SavedTranslation("English", "Hindi", "water", "पानी")
        val tree = SavedTranslation("English", "Tamil", "tree", "மரம்")
        val list = SavedTranslations.added(SavedTranslations.added(listOf(water), tree), water)

        assertEquals(listOf(water, tree), list)
        assertEquals(list, SavedTranslations.fromJson(SavedTranslations.toJson(list)))
        assertEquals(emptyList<SavedTranslation>(), SavedTranslations.fromJson("not json"))
    }

    @Test
    fun savedTranslationsStopAtTheLimit() {
        var list = emptyList<SavedTranslation>()
        repeat(SavedTranslations.LIMIT + 5) {
            list = SavedTranslations.added(list, SavedTranslation("English", "Hindi", "$it", "$it"))
        }
        assertEquals(SavedTranslations.LIMIT, list.size)
        assertEquals("${SavedTranslations.LIMIT + 4}", list.first().text)
    }
}
