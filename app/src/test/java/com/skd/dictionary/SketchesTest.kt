package com.skd.dictionary

import com.skd.dictionary.utils.ColourNames
import com.skd.dictionary.utils.SketchCoverage
import com.skd.dictionary.utils.Sketches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SketchesTest {

    private fun sketches(level: String) = Sketches.parse(File("src/main/assets/${Sketches.file(level)}").readText())

    @Test
    fun eachClassHasTwentyPicturesOfItsOwn() {
        val all = listOf("nursery", "lkg", "ukg").flatMap { level ->
            sketches(level).also { assertEquals(level, 20, it.size) }
        }
        assertEquals(60, all.map { it.name }.toSet().size)
        all.forEach { s ->
            assertTrue(s.name, s.parts.any { it.paintable })
            assertTrue(s.name, s.parts.all { it.shapes.isNotEmpty() })
            // The app draws paths of lines and curves only
            s.parts.flatMap { it.shapes }.filter { it.kind == 'd' }.forEach { shape ->
                assertTrue(s.name, shape.data.all { !it.isLetter() || it in "MLCQZ" })
            }
        }
    }

    @Test
    fun lkgHasColoursNurseryDoesNot() {
        assertEquals(20, ColourNames.MORE.size)
        assertEquals(40, (ColourNames.ALL + ColourNames.MORE).map { it.name }.toSet().size)
        assertEquals(40, (ColourNames.ALL + ColourNames.MORE).map { it.argb }.toSet().size)
    }

    @Test
    fun ukgMixesTwoColoursIntoAThird() {
        val mixes = ColourNames.MIXES
        assertEquals(16, mixes.size)
        // No colour is made twice, and no pair is mixed twice
        assertEquals(16, mixes.map { it.makes.name }.toSet().size)
        assertEquals(16, mixes.map { setOf(it.first.name, it.second.name) }.toSet().size)
        assertEquals("Red and yellow make orange.", mixes.first().said)
    }

    @Test
    fun namesTwentyColoursAndSpellsThem() {
        assertEquals(20, ColourNames.ALL.size)
        assertEquals(20, ColourNames.ALL.map { it.name }.toSet().size)
        assertEquals(20, ColourNames.ALL.map { it.argb }.toSet().size)
        val red = ColourNames.ALL.first { it.name == "Red" }
        assertEquals("R E D", red.spelled)
        val sky = ColourNames.ALL.first { it.name == "Sky Blue" }
        assertEquals("S K Y   B L U E", sky.spelled)
        // Every letter is found where it is shown
        ColourNames.ALL.forEach { c ->
            c.name.forEachIndexed { i, letter ->
                if (letter != ' ') assertEquals(c.name, letter.uppercaseChar(), c.spelled[c.spelledAt(i)])
            }
        }
        assertEquals("Red", ColourNames.nearest(0xFFEF4444.toInt()).name)
    }

    @Test
    fun countsHowMuchIsColoured() {
        // 10 x 10 spots, 10 apart: the left half is one part, the right half another that may stay white
        val owners = IntArray(100) { if (it % 10 < 5) 0 else 1 }
        val coverage = SketchCoverage(10, 10f, owners, booleanArrayOf(true, false))
        assertEquals(0f, coverage.share(), 0f)
        assertEquals(0, coverage.unfinished())
        assertEquals(0, coverage.partAt(45f, 45f, 3f))
        coverage.paint(50f, 50f, 100f) { it == 1 }
        assertEquals(0f, coverage.share(), 0f)
        coverage.paint(50f, 50f, 100f) { it == 0 }
        assertEquals(1f, coverage.share(), 0f)
        assertEquals(-1, coverage.unfinished())
        coverage.erase(50f, 50f, 100f)
        assertEquals(0f, coverage.share(), 0f)
    }
}
