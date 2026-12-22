package com.skd.dictionary

import com.skd.dictionary.utils.Pt
import com.skd.dictionary.utils.SkeletonStrokes
import com.skd.dictionary.utils.Stroke
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkeletonStrokesTest {

    private val w = 70
    private val h = 60

    /** A picture made of filled rectangles (x0, y0, x1, y1 inclusive) and discs. */
    private fun picture(vararg shapes: IntArray, discs: List<IntArray> = emptyList(), holes: List<IntArray> = emptyList()): BooleanArray {
        val g = BooleanArray(w * h)
        for (s in shapes) for (y in s[1]..s[3]) for (x in s[0]..s[2]) g[y * w + x] = true
        for (d in discs) for (y in 0 until h) for (x in 0 until w) if (hypot((x - d[0]).toFloat(), (y - d[1]).toFloat()) <= d[2]) g[y * w + x] = true
        for (d in holes) for (y in 0 until h) for (x in 0 until w) if (hypot((x - d[0]).toFloat(), (y - d[1]).toFloat()) <= d[2]) g[y * w + x] = false
        return g
    }

    private fun trace(g: BooleanArray, rtl: Boolean = false, headline: Boolean = false) =
        SkeletonStrokes.trace(g, w, h, 3f, rtl, headline)

    private fun length(s: Stroke): Float = (1 until s.size).sumOf { hypot(s[it].x - s[it - 1].x, s[it].y - s[it - 1].y).toDouble() }.toFloat()

    @Test
    fun aBarIsOneLineDrawnFromTheLeft() {
        val result = trace(picture(intArrayOf(10, 25, 60, 33)))!!
        assertEquals(1, result.strokes.size)
        val line = result.strokes[0]
        assertTrue(line.first().x < line.last().x)
        // The bar is 51 cells long; the line should cover most of it.
        assertTrue(length(line) > 45 * 3f)
    }

    @Test
    fun aStandingBarIsDrawnFromTheTop() {
        val line = trace(picture(intArrayOf(30, 8, 38, 52)))!!.strokes.single()
        assertTrue(line.first().y < line.last().y)
    }

    @Test
    fun aWritingFromTheRightStartsOnTheRight() {
        val line = trace(picture(intArrayOf(10, 25, 60, 33)), rtl = true)!!.strokes.single()
        assertTrue(line.first().x > line.last().x)
    }

    @Test
    fun aTHasABarAndAStemAndTheHeadlineComesLastWhenTheScriptHasOne() {
        val t = picture(intArrayOf(10, 8, 60, 16), intArrayOf(31, 8, 39, 52))
        val plain = trace(t)!!.strokes
        assertEquals(2, plain.size)
        val bar = { s: Stroke -> abs(s.first().y - s.last().y) < 12f }
        assertTrue("bar first", bar(plain[0]))
        val hung = trace(t, headline = true)!!.strokes
        assertEquals(2, hung.size)
        assertTrue("stem first", !bar(hung[0]))
        assertTrue("headline last", bar(hung[1]))
    }

    private fun abs(v: Float) = kotlin.math.abs(v)

    @Test
    fun aTopBarOverTwoStemsIsCutIntoTwoStemsAndABarDrawnLast() {
        // Like the Devanagari ग: the bar and both stems bend into one line in the skeleton.
        val arch = picture(intArrayOf(10, 8, 60, 16), intArrayOf(10, 8, 18, 52), intArrayOf(52, 8, 60, 52))
        val strokes = trace(arch, headline = true)!!.strokes
        assertEquals(3, strokes.size)
        val bar = strokes.last()
        assertTrue("bar runs across", abs(bar.last().x - bar.first().x) > 40 * 3f)
        assertTrue("bar is level", abs(bar.last().y - bar.first().y) < 3f)
        assertTrue("left stem first", strokes[0].first().x < strokes[1].first().x)
        for (stem in strokes.take(2)) {
            assertTrue("stems go down", stem.last().y - stem.first().y > 30 * 3f)
            // Each stem starts on the bar.
            assertTrue(abs(stem.first().y - bar.first().y) < 6f)
        }
    }

    @Test
    fun withoutAHeadlineTheArchStaysOneLine() {
        val arch = picture(intArrayOf(10, 8, 60, 16), intArrayOf(10, 8, 18, 52), intArrayOf(52, 8, 60, 52))
        assertEquals(1, trace(arch, headline = false)!!.strokes.size)
    }

    @Test
    fun aCrossIsTwoLinesThatCarryStraightOn() {
        val cross = picture(intArrayOf(8, 26, 62, 34), intArrayOf(31, 4, 39, 56))
        val result = trace(cross)!!
        assertEquals(2, result.strokes.size)
        // Each line runs the full width or height, not just to the middle.
        val spans = result.strokes.map { s -> maxOf(abs(s.first().x - s.last().x), abs(s.first().y - s.last().y)) }
        assertTrue(spans.all { it > 40 * 3f })
    }

    @Test
    fun aRingIsOneClosedLineStartingAtTheTopAndGoingAgainstTheClock() {
        val ring = picture(discs = listOf(intArrayOf(35, 30, 20)), holes = listOf(intArrayOf(35, 30, 11)))
        val line = trace(ring)!!.strokes.single()
        assertTrue(hypot(line.first().x - line.last().x, line.first().y - line.last().y) < 12f)
        val top = line.minOf { it.y }
        assertTrue(line.first().y - top < 6f)
        // Against the clock from the top means going to the left first.
        assertTrue(line[2].x < line[0].x)
    }

    @Test
    fun aDotIsDrawnAfterTheBody() {
        val picture = picture(intArrayOf(10, 40, 60, 48), intArrayOf(33, 8, 37, 12))
        val strokes = trace(picture)!!.strokes
        assertEquals(2, strokes.size)
        assertTrue("body first", length(strokes[0]) > length(strokes[1]))
        assertTrue(strokes[1].first().y < strokes[0].first().y)
    }

    @Test
    fun aShortStubOnABarIsNotALine() {
        // A thick bar with a tiny nub on its end should not grow a second line.
        val strokes = trace(picture(intArrayOf(10, 25, 60, 35), intArrayOf(60, 22, 62, 25)))!!.strokes
        assertEquals(1, strokes.size)
    }

    @Test
    fun nothingDrawnGivesNoLines() {
        assertEquals(null, trace(BooleanArray(w * h)))
    }

    @Test
    fun theLinesAreEvenlySpacedPoints() {
        val line = trace(picture(intArrayOf(10, 25, 60, 33)))!!.strokes.single()
        for (i in 1 until line.size - 1) {
            val gap = hypot(line[i].x - line[i - 1].x, line[i].y - line[i - 1].y)
            assertEquals(8f, gap, 0.5f)
        }
    }

    // ---- a known way of writing decides the order and the direction ----

    private val bar = intArrayOf(10, 8, 60, 16)
    private val stem = intArrayOf(54, 8, 60, 52)
    private val bowl = listOf(intArrayOf(26, 36, 14))

    private fun recipe(text: String): List<Stroke> = text.split("|").map { s ->
        s.trim().split(" ").map { val (x, y) = it.split(","); Pt(x.toFloat(), y.toFloat()) }
    }

    private fun order(g: BooleanArray, text: String) = SkeletonStrokes.trace(g, w, h, 3f, false, true, recipe(text))!!.strokes

    @Test
    fun theStemIsDrawnFromTheTopThenTheHeadlineLeftToRight() {
        // A stem under a bar: the recipe says stem first, bar last.
        val strokes = order(picture(bar, stem), "90,15 90,50 90,100 | 5,5 40,5 95,5")
        assertEquals(2, strokes.size)
        assertTrue("stem first", abs(strokes[0].first().y - strokes[0].last().y) > 20f)
        assertTrue("stem runs down", strokes[0].first().y < strokes[0].last().y)
        assertTrue("bar last", abs(strokes[1].first().y - strokes[1].last().y) < 12f)
        assertTrue("bar runs right", strokes[1].first().x < strokes[1].last().x)
    }

    @Test
    fun theRecipeCanTurnALineTheOtherWay() {
        // A stem written from the bottom up, against the usual direction.
        val strokes = order(picture(stem), "50,100 50,50 50,0")
        assertEquals(1, strokes.size)
        assertTrue(strokes[0].first().y > strokes[0].last().y)
    }

    @Test
    fun theBodyOfALetterComesBeforeItsStemWhenTheRecipeSaysSo() {
        val g = picture(bar, stem, discs = bowl)
        val strokes = order(g, "10,60 30,45 50,60 30,75 10,60 | 90,15 90,50 90,100 | 5,5 40,5 95,5")
        assertTrue(strokes.size >= 3)
        // The first line is the bowl on the left (the stem is at 162 or more), the last one is the bar along the top.
        assertTrue(strokes.first().all { it.x < 140f })
        assertTrue(abs(strokes.last().first().y - strokes.last().last().y) < 12f)
    }

    @Test
    fun everyDevanagariRecipeIsMadeOfPointsInsideTheLetter() {
        val letters = com.skd.dictionary.utils.Alphabets.all.first { it.name == com.skd.dictionary.constant.StringConstant.HINDI }
            .letterGroups.flatMap { g -> g.letters.map { it.glyph } }
        var found = 0
        for (l in letters) {
            val r = com.skd.dictionary.utils.DevanagariOrder.of(l) ?: continue
            found++
            assertTrue(l, r.isNotEmpty())
            for (s in r) { assertTrue(l, s.size >= 2); for (p in s) assertTrue(l, p.x in -5f..105f && p.y in -5f..105f) }
        }
        // Almost every letter of the alphabet has one; only the joined letters are left out.
        assertTrue("found $found", found >= letters.size - 4)
    }

    /** How far a point is from the segment between two points. */
    private fun gap(a: Pt, b: Pt, px: Float, py: Float): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val along = if (dx == 0f && dy == 0f) 0f else (((px - a.x) * dx + (py - a.y) * dy) / (dx * dx + dy * dy)).coerceIn(0f, 1f)
        return hypot(a.x + along * dx - px, a.y + along * dy - py)
    }

    @Test
    fun everyPartOfALetterIsWithinReachOfALine() {
        // A bowl hung from a bar with a stem that runs on below it: the foot of the stem is short, and
        // must still get a line, or the child would colour the letter and leave it grey.
        val g = picture(intArrayOf(8, 6, 62, 14), intArrayOf(48, 6, 56, 56), discs = listOf(intArrayOf(28, 32, 12)), holes = listOf(intArrayOf(28, 32, 5)))
        val result = SkeletonStrokes.trace(g, w, h, 3f, false, true)!!
        // The trail is half its width either side of the line; a cell of 3 units counts as reached when any part of it is, so its centre may be half a diagonal further.
        val reach = 0.5f * maxOf(46f, 1.25f * result.thickness) + 0.71f * 3f
        var worst = 0f
        for (y in 0 until h) for (x in 0 until w) if (g[y * w + x]) {
            val px = (x + 0.5f) * 3f
            val py = (y + 0.5f) * 3f
            // The trail is a continuous line, so it is the distance to the line between points that counts.
            val d = result.strokes.minOf { s -> (1 until s.size).minOfOrNull { gap(s[it - 1], s[it], px, py) } ?: hypot(s[0].x - px, s[0].y - py) }
            if (d > worst) worst = d
        }
        assertTrue("worst $worst reach $reach", worst <= reach)
    }
}
