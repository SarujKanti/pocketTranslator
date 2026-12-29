package com.skd.dictionary

import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.Spelling
import org.junit.Assert.assertEquals
import org.junit.Test

class SpellingTest {

    private fun said(word: String) = Spelling.steps(word).map { it.said }

    @Test
    fun twoOfTheSameLetterAreSaidTogether() {
        assertEquals(listOf("B", "A", "double L"), said("Ball"))
        assertEquals(listOf("B", "A", "double L", "double O", "N"), said("Balloon"))
    }

    @Test
    fun spacesAndHyphensArePassedOver() {
        assertEquals(listOf("I", "C", "E", "C", "R", "E", "A", "M"), said("Ice cream"))
        assertEquals(listOf("X", "R", "A", "Y"), said("X-ray"))
    }

    @Test
    fun eachStepPointsAtItsOwnLetters() {
        assertEquals(listOf(0..0, 1..1, 2..3), Spelling.steps("Ball").map { it.places })
    }

    @Test
    fun everyLetterHasFiveWordsToSay() {
        Alphabets.all[0].groups[0].letters.forEach { letter ->
            val words = letter.examples.take(5)
            assertEquals(letter.glyph, 5, words.size)
            words.forEach { assertEquals(it.word, letter.glyph.first(), it.word.first().uppercaseChar()) }
        }
    }
}
