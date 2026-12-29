package com.skd.dictionary

import com.skd.dictionary.fragment.WordsFragment
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.WordPictures
import org.junit.Assert.assertEquals
import org.junit.Test

class WordPicturesTest {

    private val letters = Alphabets.all[0].groups[0].letters

    private fun words(classIndex: Int, letter: Int) =
        WordsFragment.wordsFor(classIndex, letters[letter].glyph.first()).map { it.word }

    @Test
    fun nurseryHasTwoWordsLkgThreeAndUkgFive() {
        letters.indices.forEach { letter ->
            assertEquals(letters[letter].glyph, listOf(2, 3, 5), (0..2).map { words(it, letter).size })
        }
    }

    @Test
    fun everyWordStartsWithItsLetter() {
        letters.indices.forEach { letter ->
            (0..2).flatMap { words(it, letter) }.forEach { assertEquals(it, letters[letter].glyph.first(), it.first()) }
        }
    }

    @Test
    fun noWordIsRepeatedAndEachHasItsOwnDrawing() {
        val all = letters.indices.flatMap { letter -> (0..2).flatMap { words(it, letter) } }
        assertEquals(all.size, all.toSet().size)
        assertEquals(emptyList<String>(), all.filter { WordPictures.of(it) == null })
        assertEquals(all.size, all.map { WordPictures.of(it) }.toSet().size)
    }
}
