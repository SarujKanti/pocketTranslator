package com.skd.dictionary

import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ColourLines
import com.skd.dictionary.utils.ColourPlan
import com.skd.dictionary.utils.DigitStrokes
import com.skd.dictionary.utils.Drawings
import com.skd.dictionary.utils.NumberGames
import com.skd.dictionary.utils.NumberWords
import com.skd.dictionary.utils.Palette
import com.skd.dictionary.utils.PartSpec
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadingCatalogue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class NumbersAndColoursTest {

    @Test
    fun aNumberIsShownAsTensAndOnes() {
        assertEquals("7 ones", NumberGames.tensAndOnes(7))
        assertEquals("1 ten + 1 one", NumberGames.tensAndOnes(11))
        assertEquals("4 tens + 2 ones", NumberGames.tensAndOnes(42))
        assertEquals("10 tens", NumberGames.tensAndOnes(100))
    }

    private val assets = "src/main/assets/read/en"
    private val audio = "../read_audio/src/main/assets/read/en/audio"
    private val drawings = Drawings.parse(File("$assets/colour/drawings.txt").readText()).associateBy { it.name }
    private val plan = ColourPlan.parse(File("$assets/colour/plan.txt").readText())

    private fun recorded(line: String) = File("$audio/clips/${ClipPlayer.slug(line)}.ogg").isFile

    @Test
    fun eachClassHasItsOwnColouringPictures() {
        val levels = listOf("nursery", "lkg", "ukg").map { com.skd.dictionary.utils.ColourLevels.pictures(drawings.values, it) }
        levels.forEach { assertTrue("too few pictures: ${it.size}", it.size >= 15) }
        val names = levels.map { list -> list.map { it.name }.toSet() }
        assertTrue("a picture is in two classes", names[0].intersect(names[1]).isEmpty() && names[0].intersect(names[2]).isEmpty() && names[1].intersect(names[2]).isEmpty())
        assertEquals("every picture is in a class", drawings.size, names.sumOf { it.size })
    }

    @Test
    fun saysNumbersTheWayChildrenLearnThem() {
        assertEquals("seven", NumberWords.of(7))
        assertEquals("forty-two", NumberWords.of(42))
        assertEquals("ninety", NumberWords.of(90))
        assertEquals("one hundred", NumberWords.of(100))
        assertEquals("Two threes are six.", NumberGames.tableLine(2, 3))
        assertEquals("Five ones is five.", NumberGames.tableLine(5, 1))
    }

    @Test
    fun everyGameHasSixFairRoundsAtEveryLevel() {
        val random = Random(7)
        for ((level, tiles) in NumberGames.TILES) {
            for (game in tiles.filter { it !in listOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART) }) {
                repeat(50) {
                    val rounds = NumberGames.rounds(level, game, random)
                    assertEquals("$level $game", NumberGames.ROUNDS, rounds.size)
                    rounds.forEach { r ->
                        assertTrue("$level $game ${r.prompt}", r.right in r.answers.indices)
                        assertEquals("$level $game ${r.answers}", r.answers.size, r.answers.toSet().size)
                        assertEquals(r.answers.size, r.said.size)
                        if (r.train.isNotEmpty()) assertEquals(1, r.train.count { it == "?" })
                        // Never beyond what the age group knows
                        r.answers.mapNotNull { it.toIntOrNull() }.forEach { n ->
                            assertTrue("$level $game $n", n in 0..(if (game == NumberGames.TABLES) 50 else NumberGames.top(level) + 2))
                        }
                    }
                }
            }
        }
    }

    @Test
    fun theRightAnswerIsRight() {
        val random = Random(11)
        repeat(300) {
            NumberGames.round("ukg", NumberGames.ADD, it % 6, random).let { r ->
                val (a, b) = r.groups
                assertEquals((a + b).toString(), r.answers[r.right])
            }
            NumberGames.round("ukg", NumberGames.TAKE, it % 6, random).let { r ->
                assertEquals((r.groups[0] - r.takeAway).toString(), r.answers[r.right])
            }
            NumberGames.round("ukg", NumberGames.TABLES, 0, random).let { r ->
                assertEquals((r.groups.size * r.groups[0]).toString(), r.answers[r.right])
            }
            NumberGames.round("lkg", NumberGames.COUNT, it % 6, random).let { r ->
                assertEquals(r.groups[0].toString(), r.answers[r.right])
            }
            NumberGames.round("nursery", NumberGames.MORE, it % 6, random).let { r ->
                assertTrue(r.groups[r.right] > r.groups[1 - r.right])
            }
        }
    }

    @Test
    fun everythingTheNumberGamesSayIsRecorded() {
        val said = mutableSetOf<String>()
        val random = Random(3)
        for ((level, tiles) in NumberGames.TILES) {
            said += tiles.map { NumberGames.intro(it) }
            for (game in tiles.filter { it !in listOf(NumberGames.CHART, NumberGames.TRACE, NumberGames.TABLE_CHART) }) {
                repeat(400) {
                    NumberGames.rounds(level, game, random).forEach { r ->
                        said += r.prompt
                        said += r.said
                        said += r.after.split(NumberGames.PAUSE)
                    }
                }
            }
        }
        said += (0..100).map { NumberWords.of(it) }
        said += NumberGames.COUNT_TAP
        said.forEach { assertTrue("no clip for \"$it\"", recorded(it)) }
    }

    @Test
    fun everyDigitCanBeWritten() {
        for (c in '0'..'9') {
            val strokes = DigitStrokes.of(c)
            assertTrue("$c", strokes.isNotEmpty())
            strokes.flatten().forEach { p ->
                assertTrue("$c $p", p.x in -1f..DigitStrokes.WIDTH + 1 && p.y in -1f..DigitStrokes.HEIGHT + 1)
            }
        }
    }

    @Test
    fun everyStoryAndRhymeOfNurseryLkgAndUkgHasAColourGame() {
        val bySlug = plan.associateBy { it.slug }
        for (group in ReadingCatalogue.groups.take(3)) {
            val level = ReadGames.level(group)
            for (title in group.stories + group.poems) {
                val task = bySlug[ReadingCatalogue.slug(title)]
                assertTrue("no colour game for $title", task != null)
                assertEquals(title, level, task!!.level)
                val spec = task.spec(drawings)
                assertTrue("no picture ${task.drawing} for $title", spec != null)
                assertTrue("$title ${spec!!.mainColour}", spec.mainColour in Palette.COLOURS)
                // Colouring to match needs a part with a colour to copy
                if (!task.free) assertTrue("nothing to colour in ${task.drawing} for $title", spec.paintParts.isNotEmpty())
            }
        }
    }

    @Test
    fun everyPictureIsWellFormed() {
        assertTrue(drawings.size >= 50)
        for (d in drawings.values) {
            assertTrue(d.name, d.parts.any { it.kind == PartSpec.PAINT })
            d.parts.filter { it.kind == PartSpec.PAINT || it.kind == PartSpec.FIXED }.forEach {
                assertTrue("${d.name} ${it.colour}", it.colour in Palette.COLOURS)
            }
            d.parts.flatMap { it.shapes }.forEach { s ->
                when (s.kind) {
                    'c' -> assertEquals(d.name, 3, s.numbers.size)
                    'e' -> assertTrue(d.name, s.numbers.size in 4..5)
                    'r' -> assertTrue(d.name, s.numbers.size in 4..5)
                    'p' -> assertTrue(d.name, s.numbers.size >= 6 && s.numbers.size % 2 == 0)
                    'd' -> assertTrue(d.name, s.data.startsWith("M"))
                    else -> throw AssertionError("${d.name} ${s.kind}")
                }
            }
        }
    }

    @Test
    fun colourGamesInPlayUseRealPictures() {
        for (level in listOf("lkg", "ukg")) {
            ReadGames.parsePlay(File("$assets/play/$level.txt").readText()).filter { it.game == ReadGames.COLOUR_PAINT }.forEach { r ->
                val d = drawings[r.word]
                assertTrue(r.word, d != null)
                assertEquals(r.word, d!!.thing, r.thing)
                assertTrue(r.word, d.paintParts.size >= (if (level == "ukg") 2 else 1))
            }
        }
        for (level in listOf("nursery", "lkg", "ukg")) {
            ReadGames.parsePlay(File("$assets/play/$level.txt").readText()).filter { it.game == ReadGames.COLOUR_FREE }.forEach { r ->
                assertEquals(r.word, drawings[r.word]?.thing, r.thing)
            }
        }
        ReadGames.parsePlay(File("$assets/play/nursery.txt").readText()).filter { it.game == ReadGames.COLOUR_POP }.forEach { r ->
            assertTrue(r.word, r.word in Palette.COLOURS && r.others.all { it in Palette.COLOURS } && r.word !in r.others)
        }
    }

    @Test
    fun everythingTheColourGamesSayIsRecorded() {
        val said = mutableListOf<String>()
        said += Palette.COLOURS.keys
        said += Palette.COLOURS.keys.map(ColourLines::notThat)
        said += listOf(ColourLines.TRY_ANOTHER, ColourLines.PICK_FIRST, ColourLines.GAME_POP, ColourLines.GAME_PAINT,
            ColourLines.GAME_FREE, ColourLines.DONE_FREE)
        for (task in plan) {
            val spec = task.spec(drawings)!!
            said += task.ask(spec.thing)
            if (!task.free) said += ColourLines.donePaint(spec.thing)
        }
        said.forEach { assertTrue("no clip for \"$it\"", recorded(it)) }
    }
}
