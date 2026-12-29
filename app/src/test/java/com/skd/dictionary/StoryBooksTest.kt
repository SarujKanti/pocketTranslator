package com.skd.dictionary

import com.skd.dictionary.utils.BookActivity
import com.skd.dictionary.utils.StoryBooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StoryBooksTest {

    private val assets = "src/main/assets/read/en"
    private val audio = "../read_audio/src/main/assets/read/en/audio"

    @Test
    fun readsABookPlan() {
        val plan = StoryBooks.parse(
            "look: a cat\nsound: home\npage 1: a cat\nact: Meow! | 🐱\npage 2-3: a dog\n" +
                "count: Count! | 🍎 | 3\nfind: Find the cat | 🐱 | 🐶 🐭\nquiz: Who? | Cat | Dog\n"
        )
        assertEquals("a cat", plan.look)
        assertEquals("home", plan.sound)
        assertEquals(2, plan.pages.size)
        assertEquals(BookActivity.ACT, plan.pages[0].activities.single().kind)
        assertEquals(2, plan.pages[1].first)
        assertEquals(3, plan.pages[1].last)
        assertEquals(3, plan.pages[1].activities[0].count)
        assertEquals(listOf("🐶", "🐭"), plan.pages[1].activities[1].answers)
        assertEquals(listOf("Cat", "Dog"), plan.quiz.single().answers)
    }

    @Test
    fun splitsParagraphs() {
        val words = "One.\n\nTwo two.\n\n\nThree."
        val p = StoryBooks.paragraphs(words)
        assertEquals(3, p.size)
        assertEquals("Two two.", words.substring(p[1].first, p[1].last + 1))
        assertEquals(1, StoryBooks.pageAt(listOf(p[0], p[1]), p[1].first))
    }

    /** Every story has a book, and its pages cover every paragraph in order, each once. */
    @Test
    fun everyStoryHasAWholeBook() {
        val sounds = File("$audio/ambient").list()!!.map { it.removeSuffix(".ogg") }.toSet()
        val stories = File("$assets/story").listFiles()!!.filter { it.name.endsWith(".txt") }
        assertTrue(stories.isNotEmpty())
        for (story in stories) {
            val book = File("$assets/book/${story.name}")
            assertTrue("no book for ${story.name}", book.exists())
            val plan = StoryBooks.parse(book.readText())
            val paragraphs = StoryBooks.paragraphs(story.readText()).size
            assertTrue("${story.name}: no look", plan.look.isNotBlank())
            assertTrue("${story.name}: sound ${plan.sound}", plan.sound in sounds)
            var next = 1
            for (page in plan.pages) {
                assertEquals("${story.name}: page starts", next, page.first)
                assertTrue("${story.name}: page ends", page.last >= page.first)
                assertTrue("${story.name}: scene", page.scene.isNotBlank())
                for (a in page.activities) {
                    when (a.kind) {
                        BookActivity.COUNT -> assertTrue(a.count in 2..6)
                        BookActivity.FIND -> assertTrue(a.answers.isNotEmpty())
                        BookActivity.PICK -> assertTrue(a.answers.size >= 2)
                    }
                }
                next = page.last + 1
            }
            assertEquals("${story.name}: pages cover the story", paragraphs + 1, next)
            assertTrue("${story.name}: quiz", plan.quiz.isNotEmpty())
            plan.quiz.forEach { assertTrue(it.answers.size >= 2) }
        }
    }
}
