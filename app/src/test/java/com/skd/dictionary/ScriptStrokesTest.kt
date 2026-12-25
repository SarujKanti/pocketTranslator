package com.skd.dictionary

import com.skd.dictionary.constant.StringConstant
import com.skd.dictionary.utils.Alphabets
import com.skd.dictionary.utils.ScriptStrokes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ScriptStrokesTest {

    private fun table(code: String) =
        ScriptStrokes.parse(File("src/main/assets/tracing/$code.txt").readLines(Charsets.UTF_8).asSequence())

    @Test
    fun `every Hindi and Telugu letter has school tracing lines`() {
        for ((name, code) in listOf(StringConstant.HINDI to "hi", StringConstant.TELUGU to "te")) {
            val lines = table(code)
            val alphabet = Alphabets.all.first { it.name == name }
            val missing = alphabet.groups.flatMap { it.letters }.map { it.glyph }.filter { it !in lines }
            assertTrue("$name letters without tracing lines: $missing", missing.isEmpty())
        }
    }

    @Test
    fun `Marathi shares the Hindi lines for the letters they have in common`() {
        assertTrue(ScriptStrokes.covers(StringConstant.MARATHI))
        val lines = table("hi")
        val marathi = Alphabets.all.first { it.name == StringConstant.MARATHI }
        val missing = marathi.groups.flatMap { it.letters }.map { it.glyph }.filter { it !in lines }
        // Only Marathi writes these, so they are traced from their shape
        assertEquals(listOf("ॲ", "ऑ", "ळ"), missing)
    }

    @Test
    fun `tracing lines stay on the letter`() {
        for (code in listOf("hi", "te")) {
            for ((letter, strokes) in table(code)) {
                for (point in strokes.flatten()) {
                    assertTrue("$code $letter point $point is off the letter", point.x in -5f..105f && point.y in -5f..105f)
                }
            }
        }
    }
}
