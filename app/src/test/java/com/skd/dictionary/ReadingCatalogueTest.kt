package com.skd.dictionary

import com.skd.dictionary.utils.ReadingCatalogue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadingCatalogueTest {

    @Test
    fun everyLevelListsTenStoriesAndTenPoems() {
        assertEquals(8, ReadingCatalogue.groups.size)
        ReadingCatalogue.groups.forEach { group ->
            assertEquals(group.name, 10, group.stories.distinct().size)
            assertEquals(group.name, 10, group.poems.distinct().size)
        }
    }

    @Test
    fun aTitleBecomesAPlainFileName() {
        assertEquals("haldis_adventure", ReadingCatalogue.slug("Haldi's Adventure"))
        assertEquals("ring_a_ring_o_roses", ReadingCatalogue.slug("Ring-a-Ring o' Roses"))
        assertEquals("wake_up", ReadingCatalogue.slug("Wake Up!"))
    }

    /** A misnamed file would never show, and its title would stay "coming soon". */
    @Test
    fun everyTextFileBelongsToATitle() {
        val stories = ReadingCatalogue.groups.flatMap { it.stories }
        val poems = ReadingCatalogue.groups.flatMap { it.poems }
        listOf("story" to stories, "poem" to poems).forEach { (folder, titles) ->
            val names = titles.map { ReadingCatalogue.slug(it) + ".txt" }.toSet()
            File("src/main/assets/read/en/$folder").listFiles().orEmpty().forEach {
                assertTrue("$folder/${it.name} matches no title", it.name in names)
            }
        }
    }
}
