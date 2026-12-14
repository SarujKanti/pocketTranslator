package com.skd.dictionary

import com.skd.dictionary.utils.StoryMaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StoryMakerTest {

    private val assets = "src/main/assets/read/en/create"
    private val kinds = StoryMaker.parseKinds(File("$assets/choices.txt").readText())
    private val templates = StoryMaker.parseTemplates(File("$assets/templates.txt").readText())

    private val good = "HERO had a little puppy. They played in the sun.\n\n" +
        "One day the puppy ran after a red ball. HERO ran too, and found it by the pond.\n\n" +
        "At night, HERO and the puppy slept side by side. It was the best day ever, and they smiled."

    @Test
    fun hasFourKindsOfStoryWithThreeChoicesEach() {
        assertEquals(4, kinds.size)
        kinds.forEach { kind ->
            assertEquals(kind.id, 3, kind.choices.size)
            kind.choices.forEach { assertEquals(it.id, 3, it.pictures.size) }
        }
    }

    @Test
    fun everyChoiceHasABookStoryThatReadsWell() {
        for (kind in kinds) for (choice in kind.choices) {
            val template = templates["${kind.id} ${choice.id}"]
            assertNotNull("${kind.id} ${choice.id}", template)
            for (girl in listOf(false, true)) {
                val pages = StoryMaker.fromBook(template!!, "Raju", girl)
                assertEquals(3, pages.size)
                pages.forEach { assertFalse(it, '{' in it || '}' in it) }
                // The child's name is in the story, and boy or girl reads right
                assertTrue("${kind.id} ${choice.id}", pages.first().contains("Raju"))
                val all = " " + pages.joinToString(" ").lowercase().replace(Regex("[^a-z]+"), " ") + " "
                if (girl) assertFalse(" he " in all || " his " in all || " him " in all)
                else assertFalse(" she " in all || " her " in all)
                // The book's stories pass the same checks as written ones
                assertNotNull(StoryMaker.check(template.joinToString("\n\n").replace("{name}", "HERO")
                    .replace(Regex("\\{[A-Za-z]+\\}"), "they")))
            }
        }
    }

    @Test
    fun theNameNeverLeavesThePhone() {
        val kind = kinds.first()
        val prompt = StoryMaker.prompt(kind, kind.choices.first(), girl = false, level = "lkg")
        val url = StoryMaker.url(prompt, 7)
        assertTrue(url.startsWith("https://text.pollinations.ai/"))
        assertTrue(StoryMaker.PLACEHOLDER in prompt)
        assertFalse("Raju" in url)
        assertEquals(listOf("Raju went home."), StoryMaker.named(listOf("HERO went home."), "Raju"))
        assertEquals(listOf("Raju and Raju's dog. Raju!"), StoryMaker.named(listOf("Tiko and TIKO's dog. tiko!"), "Raju"))
    }

    @Test
    fun cleansNames() {
        assertEquals("Raju", StoryMaker.cleanName("  raju!!1 "))
        assertEquals("Anna Maria", StoryMaker.cleanName("anna   MARIA"))
        assertEquals(20, StoryMaker.cleanName("a".repeat(40)).length)
    }

    @Test
    fun acceptsAGentleStory() {
        val pages = StoryMaker.check(good)
        assertNotNull(pages)
        assertEquals(3, pages!!.size)
        assertTrue(pages[0].startsWith("HERO had"))
        // Paragraphs on lines of their own, with no empty line between, are pages too
        val lines = StoryMaker.check(good.replace("\n\n", "\n"))!!
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("One day"))
        // One long paragraph is shared out over three pages
        assertEquals(3, StoryMaker.check(good.replace("\n\n", " "))!!.size)
    }

    @Test
    fun turnsAwayAnythingNotRight() {
        assertNull(StoryMaker.check(good.replace("red ball", "big monster")))
        assertNull(StoryMaker.check(good.replace("puppy", "Spiderman")))
        assertNull(StoryMaker.check(good + " Visit www.example.com now."))
        assertNull(StoryMaker.check(good.replace("HERO", "Tom")))
        assertNull(StoryMaker.check("HERO smiled."))
        assertNull(StoryMaker.check(good + " 😈"))
        // A note after a line of dashes is dropped, the story kept
        assertNotNull(StoryMaker.check(good + "\n\n---\nSponsored by a shop."))
    }

    @Test
    fun newPicturesFollowTheChoicesAndNeverTheName() {
        for (kind in kinds) for (choice in kind.choices) for (girl in listOf(false, true)) for (page in 0 until StoryMaker.PAGES) {
            val prompt = StoryMaker.picturePrompt(kind, choice, girl, page)
            assertNotNull("${kind.id} ${choice.id} page $page", prompt)
            prompt!!
            // Built only from the fixed lists: no stand-in name, no leftover KID word
            assertFalse(prompt, Regex("\\bKID\\b").containsMatchIn(prompt))
            assertFalse(prompt, prompt.contains(StoryMaker.PLACEHOLDER))
            // The child is the one picked, and dressed for the kind of story
            assertTrue(prompt, prompt.contains(if (girl) "little Indian girl" else "little Indian boy"))
            assertFalse(prompt, prompt.contains(if (girl) " boy" else " girl"))
            if (kind.id == "hero") assertTrue(prompt, prompt.contains("superhero costume"))
            if (kind.id == "space") assertTrue(prompt, prompt.contains("space suit"))
            assertTrue(prompt, prompt.contains("no text"))
        }
        assertNull(StoryMaker.picturePrompt(kinds[0], kinds[0].choices[0], false, StoryMaker.PAGES))
    }

    @Test
    fun splitsSentences() {
        assertEquals(listOf("Hi. ", "Go!"), StoryMaker.sentencesOf("Hi. Go!"))
    }
}
