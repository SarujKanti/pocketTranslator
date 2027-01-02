package com.skd.dictionary

import com.skd.dictionary.utils.ColourNames
import com.skd.dictionary.utils.SketchCoverage
import com.skd.dictionary.utils.Sketches
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SketchesTest {

    private val sketches = Sketches.parse(File("src/main/assets/${Sketches.FILE}").readText())

    @Test
    fun hasTwentyPicturesWithSomethingToColourEach() {
        assertEquals(20, sketches.size)
        assertEquals(20, sketches.map { it.name }.toSet().size)
        assertEquals(20, sketches.map { it.title }.toSet().size)
        sketches.forEach { s ->
            assertTrue(s.name, s.parts.any { it.paintable })
            assertTrue(s.name, s.parts.all { it.shapes.isNotEmpty() })
        }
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
