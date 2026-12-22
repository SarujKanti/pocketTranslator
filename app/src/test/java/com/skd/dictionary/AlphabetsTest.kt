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
    fun `English has 1 to 10 after ABC and abc, each with that many things to count`() {
        val english = Alphabets.all.first()
        assertEquals(3, english.groups.size)
        val numbers = english.groups[2].letters
        assertEquals((1..10).map { "$it" }, numbers.map { it.glyph })
        numbers.forEachIndexed { i, number ->
            val things = number.examples.single().emoji.replace("\n", "")
            val emoji = things.codePoints().toArray().filter { it != 0xFE0F }.size
            assertEquals(number.glyph, i + 1, emoji)
        }
        // The other languages keep their two groups
        assertTrue(Alphabets.all.drop(1).all { it.groups.size <= 2 })
    }
}
