package com.skd.dictionary

import com.skd.dictionary.utils.ReadAloudTiming
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.SpokenPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadAloudTimingTest {

    @Test
    fun readsTheTimingFile() {
        val parts = ReadAloudTiming.parse("250 1935 -1 -1\n2835 5630 0 47\n\n")
        assertEquals(listOf(SpokenPart(250, 1935, -1, -1), SpokenPart(2835, 5630, 0, 47)), parts)
        assertTrue(parts[0].isTitle)
    }

    @Test
    fun aPauseKeepsThePartJustRead() {
        val parts = ReadAloudTiming.parse("0 1000 -1 -1\n1500 3000 0 10\n3500 5000 11 20")
        assertEquals(-1, ReadAloudTiming.partAt(parts, -5))
        assertEquals(0, ReadAloudTiming.partAt(parts, 400))
        assertEquals(1, ReadAloudTiming.partAt(parts, 3200))
        assertEquals(2, ReadAloudTiming.partAt(parts, 9000))
    }

    @Test
    fun aQuoteStaysWithTheWordsAfterIt() {
        val text = "Trip, trap!\n\n\"Who is that?\" roared the troll. \"I am hungry!\""
        val parts = ReadAloudTiming.split(text, poem = false).map { text.substring(it.first, it.last + 1) }
        assertEquals(listOf("Trip, trap!", "\"Who is that?\" roared the troll.", "\"I am hungry!\""), parts)
    }

    @Test
    fun aPoemIsReadLineByLine() {
        val text = "Row, row, row your boat,\nGently down the stream.\n\nMerrily, merrily"
        val parts = ReadAloudTiming.split(text, poem = true).map { text.substring(it.first, it.last + 1) }
        assertEquals(listOf("Row, row, row your boat,", "Gently down the stream.", "Merrily, merrily"), parts)
    }

    /** An asset from the app, or from the Play download pack its class's recordings moved to. */
    private fun asset(path: String): File {
        val inApp = File("src/main/assets/$path")
        if (inApp.isFile) return inApp
        return File("../packs").listFiles().orEmpty()
            .map { File(it, "src/main/assets/$path") }
            .firstOrNull { it.isFile } ?: inApp
    }

    /** Every text that can be opened has a recording, and the recording marks the right words. */
    @Test
    fun everyTextHasAMatchingRecording() {
        listOf("story", "poem").forEach { folder ->
            File("src/main/assets/read/en/$folder").listFiles().orEmpty().forEach { file ->
                val name = file.name.removeSuffix(".txt")
                val audio = asset("read/en/audio/$folder/$name.ogg")
                val timing = asset("read/en/audio/$folder/$name.timing")
                assertTrue("$folder/$name has no recording", audio.isFile && timing.isFile)
                val text = file.readText().trim()
                val parts = ReadAloudTiming.parse(timing.readText())
                assertTrue(parts.first().isTitle)
                val read = parts.drop(1).map { text.substring(it.from, it.to) }
                assertEquals("$folder/$name", ReadAloudTiming.split(text, poem = folder == "poem")
                    .map { text.substring(it.first, it.last + 1) }, read)
                assertEquals(parts.sortedBy { it.startMs }, parts)
            }
        }
        assertTrue(ReadingCatalogue.groups.isNotEmpty())
    }

    @Test
    fun everyPoemHasAVersionWithMusic() {
        // Stories are told with voice only, over a quiet background; poems keep a sung version
        listOf("poem").forEach { folder ->
            File("src/main/assets/read/en/$folder").listFiles().orEmpty().forEach { file ->
                val name = file.name.removeSuffix(".txt")
                assertTrue("$folder/$name has no music version",
                    asset("read/en/audio/$folder/${name}_music.ogg").isFile)
                if (folder == "poem") {
                    // A sung poem keeps its own time, line by line
                    val text = file.readText().trim()
                    val parts = ReadAloudTiming.parse(asset("read/en/audio/poem/${name}_music.timing").readText())
                    assertEquals("poem/$name sung", ReadAloudTiming.split(text, poem = true)
                        .map { text.substring(it.first, it.last + 1) },
                        parts.drop(1).map { text.substring(it.from, it.to) })
                }
            }
        }
    }
}
