package com.skd.dictionary

import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.StageCast
import com.skd.dictionary.utils.WordRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadGamesTest {

    private val assets = "src/main/assets/read/en"
    private val audio = "../read_audio/src/main/assets/read/en/audio"

    @Test
    fun readsAQuizQuestion() {
        val q = ReadGames.parseQuiz("# a note\nWhich is red? | | 🍎 ~ apple | 🍌 ~ banana ~ a banana | 🍇\n").single()
        assertEquals("Which is red?", q.prompt)
        assertEquals("apple", q.right.say)
        assertEquals("a banana", q.answers[1].say)
        assertEquals("🍇", q.answers[2].say)
        assertEquals("", q.answers[2].label)
    }

    @Test
    fun readsCheers() {
        val cheers = ReadGames.parseCheers("right | Yes!\nright | Super!\nagain | Try again.")
        assertEquals(listOf("Yes!", "Super!"), cheers["right"])
        assertEquals(listOf("Try again."), cheers["again"])
    }

    @Test
    fun nurseryLkgAndUkgEachHaveTenQuestionsAndThirtyRounds() {
        for (level in listOf("nursery", "lkg", "ukg")) {
            assertTrue(ReadingCatalogue.groups.any { ReadGames.level(it) == level })
            val quiz = ReadGames.parseQuiz(File("$assets/quiz/$level.txt").readText())
            // Ten word questions and five colour questions
            assertEquals(level, 15, quiz.size)
            quiz.forEach { q ->
                assertEquals(q.prompt, 3, q.answers.size)
                assertEquals(q.prompt, 3, q.answers.map { it.symbol }.toSet().size)
            }
            val play = ReadGames.parsePlay(File("$assets/play/$level.txt").readText())
            // Each age group plays its own six or seven word games, and colour games
            val games = mapOf(
                "nursery" to setOf(ReadGames.FIND, ReadGames.PICTURE_POP, ReadGames.FISH, ReadGames.MEMORY, ReadGames.FEED_PICTURE, ReadGames.PEEK, ReadGames.COLOUR_POP, ReadGames.COLOUR_FREE),
                "lkg" to setOf(ReadGames.LETTER, ReadGames.BUILD, ReadGames.READ, ReadGames.LETTER_POP, ReadGames.MEMORY, ReadGames.FISH, ReadGames.MISSING, ReadGames.COLOUR_PAINT, ReadGames.COLOUR_FREE),
                "ukg" to setOf(ReadGames.FISH, ReadGames.BUILD, ReadGames.READ, ReadGames.RHYME, ReadGames.MEMORY, ReadGames.MISSING, ReadGames.TRAIN, ReadGames.COLOUR_PAINT, ReadGames.COLOUR_FREE),
            )
            assertEquals(level, games[level], play.map { it.game }.toSet())
            // Enough rounds of every game for a fresh mix each time it is played
            play.groupBy { it.game }.forEach { (g, list) ->
                assertTrue("$level $g", list.size >= ReadGames.roundsOf(g) + 2)
                assertTrue("$level $g", ReadGames.NAMES.containsKey(g))
            }
            play.forEach { r ->
                assertTrue(r.word, r.word.any { it.isLetter() })
                when (r.game) {
                    ReadGames.POP, ReadGames.RHYME -> assertTrue(r.word, r.others.size >= 2 && r.word !in r.others)
                    ReadGames.LETTER, ReadGames.LETTER_POP -> assertTrue(r.word, r.others.size >= 2 && r.target !in r.others && r.picture.isNotEmpty())
                    ReadGames.PICTURE_POP, ReadGames.FIND, ReadGames.PEEK, ReadGames.FEED_PICTURE ->
                        assertTrue(r.word, r.others.size >= 2 && r.others.all { "~" in it } && r.picture.isNotEmpty())
                    ReadGames.FISH -> assertTrue(r.word, r.others.size >= 2 && r.target !in r.others && (r.picture.isEmpty() || r.others.all { "~" in it }))
                    ReadGames.MEMORY -> assertTrue(r.word, r.pairs.size == (if (level == "nursery") 3 else 4) &&
                        r.pairs.all { it.first.isNotEmpty() && it.second.isNotEmpty() } && r.pairs.map { it.second }.toSet().size == r.pairs.size)
                    ReadGames.MISSING -> assertTrue(r.word, r.others.size == 2 && r.target !in r.others && r.picture.isNotEmpty())
                    ReadGames.TRAIN -> assertTrue(r.word, r.pieces.size in 3..5 && r.picture.isNotEmpty())
                    ReadGames.READ -> assertTrue(r.word, r.others.size == 2 && r.picture !in r.others)
                }
            }
        }
    }

    @Test
    fun everythingTheGamesSayIsRecorded() {
        val said = mutableListOf<String>()
        File("$assets/quiz").listFiles().orEmpty().forEach { f ->
            ReadGames.parseQuiz(f.readText()).forEach { q -> said += q.prompt; said += q.answers.map { it.say } }
        }
        File("$assets/play").listFiles().orEmpty().forEach { f ->
            val rounds = ReadGames.parsePlay(f.readText())
            said += ReadGames.playLines(rounds)
        }
        said += ReadGames.parseCheers(File("$assets/cheers.txt").readText()).values.flatten()
        said.forEach { assertTrue("no clip for \"$it\"", File("$audio/clips/${ClipPlayer.slug(it)}.ogg").isFile) }
        listOf("pop", "chime", "boop").forEach { assertTrue(File("$audio/clips/$it.ogg").isFile) }
    }

    @Test
    fun readsAWordRound() {
        val r = ReadGames.parsePlay("pop | cat | 🐱 | hat, bat\nbuild | dog | 🐶 |\nfly | x | |").let {
            assertEquals(2, it.size); it.first()
        }
        assertEquals("Feed the frog the word cat!", r.prompt)
        assertEquals(listOf("hat", "bat"), r.others)
        assertEquals(listOf("d", "o", "g"), ReadGames.parsePlay("build | dog | 🐶 |").single().letters)
    }

    @Test
    fun readsTheGamesOfEachAgeGroup() {
        val (letter, pic, find, rhyme) = ReadGames.parsePlay(
            "letter | cat | 🐱 | b, d\npicpop | cow | 🐮 | 🐱 ~ cat, 🐟 ~ fish\n" +
                "find | sun | ☀️ | 🌙 ~ moon, ⭐ ~ star\nrhyme | hat | cat | dog, sun"
        )
        assertEquals("c", letter.target)
        assertEquals("Feed the monkey the letter that cat starts with!", letter.prompt)
        assertTrue("c" in ReadGames.playLines(listOf(letter)))
        assertEquals("🐮 ~ cow", pic.target)
        assertEquals("fish", pic.said("🐟 ~ fish"))
        assertEquals("Pop the cow!", pic.prompt)
        assertEquals("Find the sun!", find.prompt)
        assertTrue("moon" in find.lines)
        assertEquals("Which word rhymes with cat?", rhyme.prompt)
        assertEquals("hat", rhyme.target)
        assertTrue("cat" in rhyme.lines && "dog" in rhyme.lines)
    }

    @Test
    fun clipNamesMatchTheRecordingTool() {
        assertEquals("pop_the_letter_b", ClipPlayer.slug("Pop the letter B!"))
        assertEquals("whats_this", ClipPlayer.slug("What’s this?"))
    }

    @Test
    fun theStageShowsWhoIsInThePart() {
        assertTrue(StageCast.castFor("The fox looked up at the crow.").size >= 2)
        assertFalse(StageCast.castFor("It was a fine day.").size > 3)
    }

    @Test
    fun eachGameIsAFreshMixOfKindsAndWords() {
        listOf("nursery", "lkg", "ukg").forEach { level ->
            val rounds = ReadGames.parsePlay(File("src/main/assets/read/en/play/$level.txt").readText())
            assertTrue("$level needs plenty of rounds", rounds.size >= 25)
            val a = ReadGames.mix(rounds, 10, kotlin.random.Random(1))
            val b = ReadGames.mix(rounds, 10, kotlin.random.Random(2))
            assertEquals(10, a.size)
            assertEquals("no word twice in $level", a.size, a.map { it.word }.distinct().size)
            assertTrue("$level games differ each time", a.map { it.word } != b.map { it.word })
            a.zipWithNext().forEach { (x, y) -> assertTrue("$level: two ${x.game} rounds in a row", x.game != y.game) }
        }
    }

    @Test
    fun theNewGamesWorkOutTheirPieces() {
        val train = WordRound(ReadGames.TRAIN, "the dog can jump", "🐶", emptyList())
        assertEquals(listOf("the", "dog", "can", "jump"), train.pieces)
        val missing = WordRound(ReadGames.MISSING, "cat", "🐱", listOf("o", "e"))
        assertEquals(1, missing.gap)
        assertEquals("a", missing.target)
        val letterPop = WordRound(ReadGames.LETTER_POP, "Sun", "☀️", listOf("m", "b"))
        assertEquals("s", letterPop.target)
        val memory = WordRound(ReadGames.MEMORY, "x", "", listOf("🐱 ~ cat", "🐶 ~ dog"))
        assertTrue(memory.pairs.contains("🐱" to "cat"))
        assertTrue(memory.pairs.contains("🐶" to "dog"))
        val fish = WordRound(ReadGames.FISH, "dog", "🐶", emptyList())
        assertEquals("🐶 ~ dog", fish.target)
        assertEquals(2, ReadGames.roundsOf(ReadGames.MEMORY))
        assertEquals(6, ReadGames.roundsOf(ReadGames.FISH))
    }

    @Test
    fun everyMissingLetterIsReallyInItsWordAndNotAmongTheWrongOnes() {
        listOf("lkg", "ukg").forEach { level ->
            ReadGames.parsePlay(File("$assets/play/$level.txt").readText()).filter { it.game == ReadGames.MISSING }.forEach { r ->
                assertTrue(r.word, r.gap in 1 until r.word.length)
                assertFalse("${r.word}: ${r.others}", r.target in r.others)
            }
        }
    }

    @Test
    fun everyTrainSentenceHasNoRepeatedWord() {
        ReadGames.parsePlay(File("$assets/play/ukg.txt").readText()).filter { it.game == ReadGames.TRAIN }.forEach { r ->
            assertEquals(r.word, r.pieces.size, r.pieces.map { it.lowercase() }.distinct().size)
        }
    }
}
