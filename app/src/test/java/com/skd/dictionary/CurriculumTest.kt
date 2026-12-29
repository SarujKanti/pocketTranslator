package com.skd.dictionary

import com.skd.dictionary.utils.Curriculum
import com.skd.dictionary.utils.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class CurriculumTest {

    private val lessons = Curriculum.courses.flatMap { course -> course.lessons.map { course.level to it } }

    @Test
    fun thereIsACourseForEachClass() {
        assertEquals(listOf("nursery", "lkg", "ukg"), Curriculum.courses.map { it.level })
        Curriculum.courses.forEach { course ->
            assertEquals(course.level, course.lessons.size, course.lessons.map { it.id }.toSet().size)
        }
    }

    @Test
    fun everyQuestionHasOneRightAnswer() {
        lessons.forEach { (level, lesson) ->
            val quiz = lesson.task as? Task.Quiz ?: return@forEach
            repeat(200) { seed ->
                val questions = quiz.make(Random(seed))
                assertTrue("$level ${lesson.id}", questions.size >= 8)
                questions.forEach { q ->
                    val labels = q.choices.map { it.label }
                    assertEquals("$level ${lesson.id} ${q.ask} $labels", labels.size, labels.toSet().size)
                    assertTrue("$level ${lesson.id} ${q.ask}", q.answer in q.choices.indices)
                }
            }
        }
    }

    @Test
    fun startingSoundsNeverOffersTwoThatSoundTheSame() {
        val quiz = Curriculum.course(1).lessons.first { it.id == "begins" }.task as Task.Quiz
        val hard = setOf("cat", "kite", "queen")
        repeat(300) { seed ->
            quiz.make(Random(seed)).forEach { q -> assertTrue(q.choices.count { it.spoken in hard } <= 1) }
        }
    }

    @Test
    fun everyCardHasSomethingToSay() {
        lessons.forEach { (level, lesson) ->
            val cards = lesson.task as? Task.Cards ?: return@forEach
            cards.groups.forEach { group ->
                assertTrue("$level ${lesson.id} ${group.name}", group.cards.isNotEmpty())
                group.cards.forEach { card ->
                    assertTrue(card.title, card.say.isNotEmpty() && card.say.none { it.isBlank() })
                    // A sounded-out word says each part and then the word
                    if (card.parts.isNotEmpty()) {
                        assertEquals(card.title, card.parts.joinToString(""), card.title)
                        assertEquals(card.title, card.parts.size + 1, card.say.size)
                    }
                }
            }
        }
    }

    @Test
    fun extraTilesNeverBelongToTheAnswer() {
        lessons.forEach { (_, lesson) ->
            val build = lesson.task as? Task.Build ?: return@forEach
            build.rounds.forEach { round ->
                assertTrue(round.say, round.tiles.size in 2..6)
                assertTrue(round.say, round.extra.none { it in round.tiles })
            }
        }
    }
}
