package com.skd.dictionary

import com.skd.dictionary.constant.StringConstant
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.LanguageConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.Character.UnicodeScript

class AlphabetsTest {

    private val scripts = mapOf(
        "English" to UnicodeScript.LATIN,
        "Hindi" to UnicodeScript.DEVANAGARI,
        "Tamil" to UnicodeScript.TAMIL,
        "Telugu" to UnicodeScript.TELUGU,
        "Kannada" to UnicodeScript.KANNADA,
        "Bengali" to UnicodeScript.BENGALI,
        "Marathi" to UnicodeScript.DEVANAGARI,
        "Gujarati" to UnicodeScript.GUJARATI,
        "Urdu" to UnicodeScript.ARABIC
    )

    @Test
    fun `every translation language can be practised`() {
        assertEquals(
            listOf("English") + LanguageConstants.indianLanguages.keys,
            Alphabets.all.map { it.name }
        )
    }

    @Test
    fun `each language has its full alphabet`() {
        val counts = Alphabets.all.associate { alphabet ->
            alphabet.name to alphabet.letterGroups.map { it.letters.size }
        }
        assertEquals(
            mapOf(
                "English" to listOf(26, 26),
                "Hindi" to listOf(14, 37),
                "Tamil" to listOf(13, 22),
                "Telugu" to listOf(16, 36),
                "Kannada" to listOf(15, 34),
                "Bengali" to listOf(11, 39),
                "Marathi" to listOf(15, 36),
                "Gujarati" to listOf(13, 34),
                "Urdu" to listOf(38)
            ),
            counts
        )
    }

    @Test
    fun `letters are written in their own script`() {
        for (alphabet in Alphabets.all) {
            val letters = alphabet.letterGroups.flatMap { it.letters }
            for (text in letters.flatMap { listOf(it.glyph, it.spoken) } + alphabet.topSample) {
                // The non-breaking space under a lone mark and spaces in names are shared.
                val wrong = text.filterNot { it == ' ' || it == ' ' }
                    .filterNot { UnicodeScript.of(it.code) == scripts[alphabet.name] }
                assertTrue("${alphabet.name}: $text", wrong.isEmpty())
            }
        }
    }

    @Test
    fun `no letter is missing a reading or listed twice`() {
        for (alphabet in Alphabets.all) {
            for (group in alphabet.letterGroups) {
                assertTrue(alphabet.name, group.letters.all { it.reading.isNotBlank() })
                val glyphs = group.letters.map { it.glyph }
                assertEquals(alphabet.name, glyphs.distinct(), glyphs)
            }
        }
    }

    @Test
    fun `English, Hindi and Telugu are ready for the kids section and English is the first language`() {
        assertEquals(false, Alphabets.all.first().kidsComingSoon)
        assertEquals("English", Alphabets.all.first().name)
        val ready = Alphabets.all.filter { !it.kidsComingSoon }.map { it.name }.toSet()
        assertEquals(setOf("English", StringConstant.HINDI, StringConstant.TELUGU), ready)
        assertEquals(6, Alphabets.all.count { it.kidsComingSoon })
    }

    @Test
    fun `Learn keeps to letters, the numbers live in the Numbers tab`() {
        assertEquals(2, Alphabets.all.first().groups.size)
        assertTrue(Alphabets.all.all { it.groups.size <= 2 })
    }
}
