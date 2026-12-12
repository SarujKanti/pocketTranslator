package com.skd.dictionary

import com.skd.dictionary.utils.CoverageMask
import com.skd.dictionary.utils.LetterStrokes
import com.skd.dictionary.utils.Pt
import com.skd.dictionary.utils.StrokeTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayTest {

    private val english = ('A'..'Z') + ('a'..'z')

    @Test
    fun `every English letter has strokes inside the board`() {
        for (letter in english) {
            val strokes = LetterStrokes.of("$letter")
            assertNotNull("$letter", strokes)
            for (stroke in strokes!!) {
                assertTrue("$letter has a stroke with a single point", stroke.size >= 2)
                for (p in stroke) {
                    assertTrue("$letter leaves the board at $p", p.x in 0f..LetterStrokes.WIDTH)
                    assertTrue("$letter leaves the board at $p", p.y in 0f..LetterStrokes.HEIGHT)
                }
            }
        }
    }

    @Test
    fun `other letters have no strokes`() {
        assertNull(LetterStrokes.of("क"))
        assertNull(LetterStrokes.of("AB"))
        assertNull(LetterStrokes.of(""))
    }

    @Test
    fun `driving the toy along every line finishes each English letter`() {
        for (letter in english) {
            val strokes = LetterStrokes.of("$letter")!!
            val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = Pt(40f, 400f))
            // The child brings the toy to the first start, then follows each line in turn.
            for (stroke in strokes) {
                assertFalse("$letter finished early", tracker.isDone)
                tracker.carry(stroke.first())
                for (p in stroke) tracker.carry(p)
            }
            assertTrue("$letter was not finished", tracker.isDone)
        }
    }

    @Test
    fun `a line is not traced from the wrong place`() {
        val strokes = LetterStrokes.of("L")!!
        val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = Pt(40f, 400f))
        // Starting at the end of the line does nothing: the toy only rides from the start.
        tracker.carry(strokes[0].last())
        assertEquals(0, tracker.current)
        assertEquals(0, tracker.reached[0])
        assertFalse(tracker.onLine)
    }

    @Test
    fun `the toy is picked up by touching it`() {
        val strokes = LetterStrokes.of("A")!!
        val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = Pt(40f, 400f))
        assertTrue(tracker.canGrab(Pt(60f, 410f)))
        assertFalse(tracker.canGrab(Pt(300f, 100f)))
    }

    @Test
    fun `starting again puts the toy back`() {
        val strokes = LetterStrokes.of("T")!!
        val park = Pt(40f, 400f)
        val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = park)
        tracker.carry(strokes[0].first())
        for (p in strokes[0]) tracker.carry(p)
        assertEquals(1, tracker.current)
        tracker.reset(park)
        assertEquals(0, tracker.current)
        assertEquals(park, tracker.tip)
        assertEquals(0, tracker.reached.sum())
    }

    @Test
    fun `colouring most of a shape finishes it`() {
        // A 20 x 20 block of cells.
        val mask = CoverageMask(20, 20, cell = 1f) { _, _ -> true }
        assertFalse(mask.isDone)
        // Sweep rows with a brush two cells wide.
        for (y in 1..19 step 2) mask.stroke(0f, y.toFloat(), 20f, y.toFloat(), radius = 1.2f)
        assertTrue(mask.progress > CoverageMask.DONE_AT)
        assertTrue(mask.isDone)
        mask.clear()
        assertEquals(0f, mask.progress, 0f)
    }

    @Test
    fun `colouring outside the shape counts for nothing`() {
        // Only the left half of the grid is part of the letter.
        val mask = CoverageMask(20, 20, cell = 1f) { column, _ -> column < 10 }
        assertFalse(mask.stroke(15f, 0f, 15f, 20f, radius = 2f))
        assertEquals(0f, mask.progress, 0f)
        assertTrue(mask.dab(5f, 5f, 2f))
        assertTrue(mask.progress > 0f)
    }
}
