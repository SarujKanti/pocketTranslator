package com.skd.dictionary

import com.skd.dictionary.utils.ReadingCatalogue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadingCatalogueTest {

    /** Nursery, LKG and UKG list 20 stories and 20 rhymes: 10 free, then 10 opened with coins. */
    @Test
    fun everyLevelListsTenStoriesAndTenPoems() {
        // Nursery, LKG and UKG for now; 8 when Class 1 to Class 5 are back
        assertEquals(3, ReadingCatalogue.groups.size)
        ReadingCatalogue.groups.forEachIndexed { i, group ->
            assertEquals(group.name, group.stories.size, group.stories.distinct().size)
            assertEquals(group.name, group.poems.size, group.poems.distinct().size)
            if (i < 3) {
                assertEquals(group.name, 20, group.stories.size)
                assertEquals(group.name, 20, group.poems.size)
            } else {
                assertEquals(group.name, 10, group.stories.size)
                assertEquals(group.name, 10, group.poems.size)
            }
        }
        // 30 extra stories and 30 extra rhymes in all, 10 of each per level
        assertEquals(30, ReadingCatalogue.groups.take(3).sumOf { it.stories.size - 10 })
        assertEquals(30, ReadingCatalogue.groups.take(3).sumOf { it.poems.size - 10 })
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
