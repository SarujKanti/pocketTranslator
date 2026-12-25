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
    fun `every Hindi, Telugu and Bengali letter has school tracing lines`() {
        for ((name, code) in listOf(StringConstant.HINDI to "hi", StringConstant.TELUGU to "te", StringConstant.BENGALI to "bn")) {
            assertTrue(ScriptStrokes.covers(name))
            val lines = table(code)
            val alphabet = Alphabets.all.first { it.name == name }
            val missing = alphabet.groups.flatMap { it.letters }.map { ScriptStrokes.key(it.glyph) }.filter { it !in lines }
            assertTrue("$name letters without tracing lines: $missing", missing.isEmpty())
        }
    }

    @Test
    fun `every Marathi letter has lines of its own or shared with Hindi`() {
        assertTrue(ScriptStrokes.covers(StringConstant.MARATHI))
        val own = table("mr")
        val hindi = table("hi")
        val marathi = Alphabets.all.first { it.name == StringConstant.MARATHI }
        val missing = marathi.groups.flatMap { it.letters }.map { it.glyph }.filter { it !in own && it !in hindi }
        assertTrue("Marathi letters without tracing lines: $missing", missing.isEmpty())
        // Marathi writes ल and श its own way, and only Marathi has ळ, ऑ and ॲ
        assertEquals(setOf("ल", "श", "ळ", "ऑ", "ॲ"), own.keys)
    }

    @Test
    fun `tracing lines stay on the letter`() {
        for (code in listOf("hi", "te", "bn", "mr")) {
            for ((letter, strokes) in table(code)) {
                for (point in strokes.flatten()) {
                    assertTrue("$code $letter point $point is off the letter", point.x in -5f..105f && point.y in -5f..105f)
                }
            }
        }
    }
}
