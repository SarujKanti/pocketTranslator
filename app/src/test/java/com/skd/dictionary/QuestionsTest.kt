package com.skd.dictionary

import com.skd.dictionary.utils.QuestionDiary
import com.skd.dictionary.utils.QuestionFile
import com.skd.dictionary.utils.ReadGames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class QuestionsTest {

    private val bundled = "src/main/assets/questions"
    private val classes = listOf("nursery", "lkg", "ukg")

    @Test
    fun everyClassHasAQuizAndWordGamesInTheApp() {
        for (level in classes) {
            assertTrue(level, ReadGames.parseQuiz(File("$bundled/en/quiz_$level.txt").readText()).size >= 10)
            assertTrue(level, ReadGames.parsePlay(File("$bundled/en/play_$level.txt").readText()).isNotEmpty())
        }
    }

    @Test
    fun everyNumbersFileInTheAppReads() {
        val files = File("$bundled/numbers").listFiles().orEmpty()
        for (level in classes) assertTrue(level, files.any { it.name.startsWith("${level}_") })
        for (file in files) {
            val lines = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
            val game = file.nameWithoutExtension.substringAfter('_')
            assertTrue(file.name, lines.isNotEmpty())
            assertTrue(file.name, lines.all { QuestionFile.parseNumberRound(it)?.game == game })
        }
    }

    @Test
    fun newQuestionsComeFirst() {
        val (picked, startOver) = QuestionDiary.pick((1..6).toList(), setOf("1", "2", "3"), 3, Random(1)) { "$it" }
        assertEquals(setOf(4, 5, 6), picked.toSet())
        assertFalse(startOver)
    }

    @Test
    fun oldQuestionsFillTheRoundWhenTooFewAreNew() {
        val (picked, startOver) = QuestionDiary.pick((1..5).toList(), setOf("1", "2", "3", "4"), 3, Random(1)) { "$it" }
        assertEquals(5, picked.first())
        assertEquals(3, picked.toSet().size)
        assertTrue(startOver)
    }

    @Test
    fun aUsedUpBankStillGivesAFullRound() {
        val (picked, startOver) = QuestionDiary.pick((1..5).toList(), (1..5).map { "$it" }.toSet(), 3, Random(1)) { "$it" }
        assertEquals(3, picked.size)
        assertTrue(startOver)
    }
}
