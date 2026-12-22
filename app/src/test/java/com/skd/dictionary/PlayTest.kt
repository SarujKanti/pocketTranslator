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
    @Test
    fun `a toy dragged off the board is kept on it`() {
        val strokes = LetterStrokes.of("A")!!
        val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = Pt(40f, 400f))
        tracker.carry(Pt(-200f, 900f))
        tracker.keepIn(30f, 30f, 270f, 470f)
        assertEquals(30f, tracker.tip.x, 0.01f)
        assertEquals(470f, tracker.tip.y, 0.01f)
    }

    @Test
    fun `on the line the toy never leaves the line, wherever the finger goes`() {
        for (letter in english) {
            val strokes = LetterStrokes.of("$letter")!!
            val tracker = StrokeTracker(strokes, near = 29f, grab = 58f, park = Pt(40f, 400f))
            tracker.carry(strokes[0].first())
            for (p in strokes[0]) {
                tracker.carry(p)
                tracker.carry(Pt(p.x + 400f, p.y + 400f))
                if (tracker.onLine) {
                    assertTrue("$letter toy left its line", strokes.flatten().any { it.x == tracker.tip.x && it.y == tracker.tip.y })
                }
            }
        }
    }

}

class ExampleWordsTest {

    private val first = { word: String -> word.lowercase().codePointAt(0) }

    @org.junit.Test
    fun everyEnglishLetterHasAWordThatStartsWithIt() {
        val english = com.skd.dictionary.utils.Alphabets.all.first { it.name == "English" }
        for (letter in english.letterGroups.flatMap { it.letters }) {
            assert(letter.examples.isNotEmpty()) { "no word for ${letter.glyph}" }
            for (example in letter.examples) {
                assert(example.word.startsWith(letter.glyph, ignoreCase = true)) {
                    "${example.word} does not start with ${letter.glyph}"
                }
            }
        }
    }

    @org.junit.Test
    fun everyWordInEveryLanguageStartsWithItsLetter() {
        for (alphabet in com.skd.dictionary.utils.Alphabets.all) {
            val letters = alphabet.letterGroups.flatMap { it.letters }
            for (letter in letters) {
                for (example in letter.examples) {
                    assert(first(example.word) == first(letter.glyph.trim())) {
                        "${alphabet.name}: ${example.word} does not start with ${letter.glyph}"
                    }
                    assert(example.emoji.isNotBlank()) { "${alphabet.name}: ${example.word} has no picture" }
                }
            }
            // A word listed for a letter that does not exist would be silently dropped.
            assert(letters.any { it.examples.isNotEmpty() }) { "${alphabet.name} has no words at all" }
        }
    }

    @org.junit.Test
    fun everyListedWordIsUsed() {
        val lists = mapOf(
            "Hindi" to com.skd.dictionary.utils.ExampleWords.hindi,
            "Marathi" to com.skd.dictionary.utils.ExampleWords.marathi,
            "Tamil" to com.skd.dictionary.utils.ExampleWords.tamil,
            "Telugu" to com.skd.dictionary.utils.ExampleWords.telugu,
            "Kannada" to com.skd.dictionary.utils.ExampleWords.kannada,
            "Bengali" to com.skd.dictionary.utils.ExampleWords.bengali,
            "Gujarati" to com.skd.dictionary.utils.ExampleWords.gujarati,
            "Urdu" to com.skd.dictionary.utils.ExampleWords.urdu
        )
        for ((name, words) in lists) {
            val alphabet = com.skd.dictionary.utils.Alphabets.all.first { it.nativeName.isNotEmpty() && it.name.contains(name, true) || it.name == name }
            val used = alphabet.letterGroups.flatMap { it.letters }.filter { it.examples.isNotEmpty() }.map { it.glyph }.toSet()
            val unused = words.keys - used
            assert(unused.isEmpty()) { "$name: words for $unused match no letter" }
        }
    }

    @org.junit.Test
    fun everyEnglishLetterIsSaidThenEachOfItsWordsWithIt() {
        val english = com.skd.dictionary.utils.Alphabets.all.first { it.name == "English" }
        for (group in english.letterGroups) for (letter in group.letters) {
            val say = english.sayings(letter)
            val capital = letter.glyph.uppercase()
            assert(say.size == 1 + letter.examples.size) { "${letter.glyph}: $say" }
            // The letter on its own comes first, said as a capital so it is not read as the word "a".
            assert(say[0] == capital) { "${letter.glyph}: ${say[0]}" }
            letter.examples.forEachIndexed { i, word ->
                assert(say[i + 1] == "$capital for ${word.spoken}") { "${letter.glyph}: ${say[i + 1]}" }
            }
        }
        val a = english.letterGroups[0].letters[0]
        val first = a.copy(examples = com.skd.dictionary.utils.ExampleWords.forTime(a.examples, 1))
        assert(english.sayings(first) == listOf("A", "A for Apple", "A for Aeroplane")) { english.sayings(first).toString() }
        // Touching one word says just that word.
        assert(english.sayings(a, a.examples[1]) == listOf("A for Aeroplane"))
    }

    @org.junit.Test
    fun aWordIsSaidTheWayEachLanguageSaysIt() {
        val all = com.skd.dictionary.utils.Alphabets.all
        assert(all.first { it.name == "English" }.said("A", "Apple") == "A for Apple")
        assert(all.first { it.name.contains("Hindi", true) }.said("अ", "अनार") == "अ से अनार")
        // The dot on a Tamil consonant is left off, so it is said as ka and not as k.
        assert(all.first { it.name.contains("Tamil", true) }.said("க்", "கிளி") == "க, கிளி")
    }

    @org.junit.Test
    fun tenTurnsShowTwentyWordsThenStartAgain() {
        val english = com.skd.dictionary.utils.Alphabets.all.first { it.name == "English" }
        val forTime = com.skd.dictionary.utils.ExampleWords::forTime
        for (letter in english.letterGroups.flatMap { it.letters }) {
            val words = letter.examples
            // X and Z have fewer: there are not twenty words a child would know with a picture
            val expected = when (letter.glyph.uppercase()) { "X" -> 10; "Z" -> 16; else -> 20 }
            assert(words.size == expected) { "${letter.glyph}: ${words.size} words" }
            assert(words.map { it.word }.toSet().size == words.size) { "${letter.glyph}: a word twice" }
            val shown = (1..10).flatMap { forTime(words, it) }
            assert(shown.toSet() == words.toSet()) { "${letter.glyph}: a word is never shown" }
            for (time in 1..10) assert(forTime(words, time + 10) == forTime(words, time))
        }
    }

    @org.junit.Test
    fun aLetterWithOneWordShowsItEveryTime() {
        val one = listOf(com.skd.dictionary.utils.Example("आम", "🥭"))
        for (time in 1..25) assert(com.skd.dictionary.utils.ExampleWords.forTime(one, time) == one)
        assert(com.skd.dictionary.utils.ExampleWords.forTime(emptyList(), 1).isEmpty())
    }
}
