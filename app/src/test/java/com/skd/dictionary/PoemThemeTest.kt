package com.skd.dictionary

import com.skd.dictionary.utils.PoemTheme
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PoemThemeTest {

    private val poems = File("src/main/assets/read/en/poem").listFiles { f -> f.extension == "txt" }!!

    @Test
    fun everyPoemPicksOutWordsItHas() {
        for (file in poems) {
            val words = file.readText().trim()
            val theme = PoemTheme.of(file.nameWithoutExtension, words)
            val places = PoemTheme.places(words, theme.keywords)
            assertTrue(file.name, places.isNotEmpty())
            assertEquals(file.name, theme.keywords.size, places.size)
        }
    }

    @Test
    fun aPoemWithoutAChosenLookTakesItsPicturesColour() {
        val theme = PoemTheme.of("a_new_poem", "The rain comes down\nOn all the town", 0xFF112233.toInt())
        assertEquals(0xFF112233.toInt(), theme.main)
        assertEquals(Scene.RAIN, theme.scene)
        assertEquals(listOf("down"), theme.keywords)
    }

    @Test
    fun aChosenLookKeepsItsOwnColour() {
        val words = "Twinkle, twinkle, little star"
        val theme = PoemTheme.of("twinkle_twinkle_little_star", words, 0xFF112233.toInt())
        assertEquals(0xFF1B2F8C.toInt(), theme.main)
        assertEquals(Scene.NIGHT, theme.scene)
    }

    @Test
    fun theColourOfAPictureIsItsStrongestHueMadeDeep() {
        val sky = 0xFF4FB0E5.toInt()
        val grey = 0xFF808080.toInt()
        val deep = PoemTheme.deepColour(intArrayOf(sky, sky, sky, grey, grey, grey, grey))!!
        val red = deep shr 16 and 0xFF
        val blue = deep and 0xFF
        assertTrue("still blue", blue > red)
        assertTrue("deep enough to write with", blue < 0xA0)
        assertNull(PoemTheme.deepColour(intArrayOf(grey, grey)))
    }

    @Test
    fun theHandDrawnPicturesStandInForTheTenFirstRhymes() {
        val pictures = File("src/main/assets/read/en/pictures/poem")
        val drawn = pictures.listFiles { f -> f.extension == "jpg" }!!.map { it.name }
        assertEquals(10, drawn.size)
        for (name in drawn) {
            val slug = name.removeSuffix("_0.jpg")
            assertTrue(name, File("src/main/assets/read/en/poem/$slug.txt").exists())
            assertTrue(name, ReadingCatalogue.groups[0].poems.any { ReadingCatalogue.slug(it) == slug })
        }
    }
}
