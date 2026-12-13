package com.skd.dictionary

import com.skd.dictionary.utils.ClipPlayer
import com.skd.dictionary.utils.ReadGames
import com.skd.dictionary.utils.ReadingCatalogue
import com.skd.dictionary.utils.StageCast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadGamesTest {

    private val assets = "src/main/assets/read/en"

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
    fun nurseryLkgAndUkgEachHaveTenQuestionsAndTenRounds() {
        for (level in listOf("nursery", "lkg", "ukg")) {
            assertTrue(ReadingCatalogue.groups.any { ReadGames.level(it) == level })
            val quiz = ReadGames.parseQuiz(File("$assets/quiz/$level.txt").readText())
            assertEquals(level, 10, quiz.size)
            quiz.forEach { q ->
                assertEquals(q.prompt, 3, q.answers.size)
                assertEquals(q.prompt, 3, q.answers.map { it.symbol }.toSet().size)
            }
            val play = ReadGames.parsePlay(File("$assets/play/$level.txt").readText())
            assertEquals(level, 10, play.size)
            // Every round is about reading a word, and all three games are played
            assertEquals(level, setOf(ReadGames.POP, ReadGames.BUILD, ReadGames.READ), play.map { it.game }.toSet())
            play.forEach { r ->
                assertTrue(r.word, r.word.any { it.isLetter() })
                when (r.game) {
                    ReadGames.POP -> assertTrue(r.word, r.others.size >= 2 && r.word !in r.others)
                    ReadGames.BUILD -> assertTrue(r.word, r.letters.size in 2..6 && r.picture.isNotEmpty())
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
            said += rounds.filter { it.game == ReadGames.POP }.flatMap { it.others }
        }
        said += ReadGames.parseCheers(File("$assets/cheers.txt").readText()).values.flatten()
        said.forEach { assertTrue("no clip for \"$it\"", File("$assets/audio/clips/${ClipPlayer.slug(it)}.ogg").isFile) }
        listOf("pop", "chime", "boop").forEach { assertTrue(File("$assets/audio/clips/$it.ogg").isFile) }
    }

    @Test
    fun readsAWordRound() {
        val r = ReadGames.parsePlay("pop | cat | 🐱 | hat, bat\nbuild | dog | 🐶 |\nfly | x | |").let {
            assertEquals(2, it.size); it.first()
        }
        assertEquals("Pop the word cat!", r.prompt)
        assertEquals(listOf("hat", "bat"), r.others)
        assertEquals(listOf("d", "o", "g"), ReadGames.parsePlay("build | dog | 🐶 |").single().letters)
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
}
