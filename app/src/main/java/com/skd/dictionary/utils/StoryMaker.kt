package com.skd.dictionary.utils

import java.net.URLEncoder
import java.util.Locale

/** A kind of story in Create my story, with the [choices] a child can pick from. */
data class StoryKind(val id: String, val emoji: String, val name: String, val about: String, val choices: List<StoryChoice>)

/** One thing a story kind can be about; [pictures] are how its three pages are drawn. */
data class StoryChoice(val id: String, val emoji: String, val name: String, val does: String, val pictures: List<String>)

/** A finished story: three pages, and whether it came from the story writer or the book. */
data class MadeStory(val pages: List<String>, val written: Boolean)

/**
 * Makes "Create my story" stories, safely, for children under 10.
 *
 * The child only types a name; everything else is picked from fixed lists. The name never leaves
 * the phone: the story writer is asked for a story about "Tiko", and the name is put in after.
 * What comes back is checked ([check]) and, if anything looks wrong, a story from the book
 * (templates.txt) is used instead.
 */
object StoryMaker {

    /** The made-up name the story writer uses; a plain name, so the writer keeps it the same every time. */
    const val PLACEHOLDER = "Tiko"

    /** The stand-in name, however the writer spelt its case, or the older "HERO". */
    private val STAND_IN = Regex("\\b(?i:tiko)\\b|\\bHERO\\b")
    const val PAGES = 3

    fun parseKinds(text: String): List<StoryKind> {
        val kinds = mutableListOf<StoryKind>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val word = line.substringBefore(' ')
            val cells = line.substringAfter(' ').split('|').map { it.trim() }
            when (word) {
                "type" -> kinds += StoryKind(cells[0], cells[1], cells[2], cells[3], emptyList())
                "choice" -> {
                    val kind = kinds.removeLastOrNull() ?: continue
                    val choice = StoryChoice(cells[0], cells[1], cells[2], cells[3], cells[4].split('~').map { it.trim() })
                    kinds += kind.copy(choices = kind.choices + choice)
                }
            }
        }
        return kinds
    }

    /** templates.txt: "kind choice" to its three pages. */
    fun parseTemplates(text: String): Map<String, List<String>> =
        text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") && '|' in it }
            .associate { line ->
                line.substringBefore('|').trim() to line.substringAfter('|').split("||").map { it.trim() }
            }

    /** A name a child typed, made safe and tidy: letters and spaces only, at most 20 letters. */
    fun cleanName(typed: String): String =
        typed.filter { it.isLetter() || it == ' ' }.trim().replace(Regex("\\s+"), " ").take(20)
            .split(' ').joinToString(" ") { w -> w.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) } }

    /** How many short sentences each page has at each level. */
    fun sentences(level: String) = when (level) {
        "nursery" -> 2
        "lkg" -> 3
        else -> 4
    }

    val SYSTEM = "You write gentle, happy picture-book stories for small children aged 3 to 8. " +
        "Use only short, simple words a small child knows. " +
        "Never include violence, fighting, weapons, danger, monsters, anything scary or sad, death, injury, " +
        "romance, kissing, bad words, food or drink for grown-ups, brands, cartoon or film characters, real people or real places. " +
        "The main character is always called $PLACEHOLDER: write the word $PLACEHOLDER every time you name them. " +
        "Write only the story in plain English, with no title, no notes, no lists and no emoji."

    /** What the story writer is asked: nothing about the child but boy or girl. */
    fun prompt(kind: StoryKind, choice: StoryChoice, girl: Boolean, level: String): String {
        val child = if (girl) "girl" else "boy"
        val pronouns = if (girl) "she and her" else "he and him"
        return "Write ${kind.about}. It is about a little $child called $PLACEHOLDER who ${choice.does}. " +
            "Use $pronouns for $PLACEHOLDER. Write exactly $PAGES short paragraphs separated by empty lines. " +
            "Each paragraph has ${sentences(level)} short sentences. $PLACEHOLDER is kind and helps others, " +
            "and the story ends happily."
    }

    /** The address that asks the free story writer (Pollinations, no key) for a story. */
    fun url(prompt: String, seed: Int): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        return "https://text.pollinations.ai/${enc(prompt)}?system=${enc(SYSTEM)}&private=true&seed=$seed"
    }

    private val BLOCKED = setOf(
        "kill", "kills", "killed", "die", "dies", "died", "dead", "death", "blood", "bloody", "gun", "guns",
        "knife", "knives", "sword", "swords", "weapon", "weapons", "fight", "fights", "fighting", "fought",
        "punch", "punched", "hurt", "hurts", "injured", "attack", "attacked", "war",
        "bomb", "monster", "monsters", "ghost", "ghosts", "scary", "scared", "afraid", "fear", "frightened",
        "terrified", "devil", "demon", "evil", "witch", "hate", "hated", "stupid", "idiot", "dumb", "ugly",
        "kiss", "kissed", "kissing", "romance", "romantic", "boyfriend", "girlfriend", "marry",
        "married", "sexy", "beer", "wine", "alcohol", "drunk", "drug", "drugs", "smoke", "smoking",
        "cigarette", "poison", "steal", "stole", "thief", "robber", "police", "jail", "prison", "gamble",
        "sponsor", "sponsored", "advert", "advertisement", "ad", "ads", "pollinations", "subscribe", "click",
        "superman", "batman", "spiderman", "spider-man", "hulk", "disney", "marvel", "elsa", "mickey",
        "pokemon", "pikachu", "barbie", "peppa", "doraemon", "bheem", "avengers", "ironman",
    )

    /**
     * Checks a story from the story writer and puts it into pages, or gives null if it should not
     * be shown to a child: wrong length, odd characters, links, a blocked word, or no hero.
     */
    fun check(answer: String): List<String>? {
        var text = answer.replace("\r", "").trim()
        // Anything after a line of dashes is not the story (writers sometimes add notes there)
        text = text.split(Regex("\\n\\s*(-{3,}|\\*{3,}|_{3,})")).first().trim()
        text = text.replace("**", "").replace("__", "").replace("—", ", ").replace("–", "-").replace("…", "...")
        if (text.isEmpty()) return null
        if (Regex("[^A-Za-z0-9 \\n.,!?'\"’‘“”:;()-]").containsMatchIn(text)) return null
        val lower = text.lowercase(Locale.ROOT)
        if ("http" in lower || "www" in lower || ".com" in lower) return null
        val words = Regex("[A-Za-z’'-]+").findAll(text).map { it.value }.toList()
        if (words.size !in 25..220) return null
        if (words.any { it.lowercase(Locale.ROOT).trim('\'', '’', '-') in BLOCKED }) return null
        if (!STAND_IN.containsMatchIn(text)) return null
        fun split(by: Regex) = text.split(by).map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
        var pages = split(Regex("\\n\\s*\\n"))
        // Some answers put each paragraph on its own line, with no empty line between
        if (pages.size < PAGES) split(Regex("\\n")).takeIf { it.size == PAGES }?.let { pages = it }
        if (pages.size < PAGES) {
            // One long paragraph: share its sentences out over the pages
            val sentences = Regex("[^.!?]+[.!?]+[\"”’]?").findAll(text.replace(Regex("\\s+"), " ")).map { it.value.trim() }.toList()
            if (sentences.size < PAGES) return null
            val each = (sentences.size + PAGES - 1) / PAGES
            pages = sentences.chunked(each).map { it.joinToString(" ") }
        }
        if (pages.size > PAGES) pages = pages.take(PAGES - 1) + pages.drop(PAGES - 1).joinToString(" ")
        if (pages.size != PAGES) return null
        return pages
    }

    /** Puts the child's [name] into a checked story. */
    fun named(pages: List<String>, name: String): List<String> =
        pages.map { STAND_IN.replace(it, Regex.escapeReplacement(name)) }

    /** A story from the book, for when the writer can't be reached or its story was not right. */
    fun fromBook(template: List<String>, name: String, girl: Boolean): List<String> {
        val words = if (girl) listOf("she", "her", "her") else listOf("he", "his", "him")
        return template.map { page ->
            page.replace("{name}", name)
                .replace("{He}", words[0].replaceFirstChar { it.uppercase() })
                .replace("{His}", words[1].replaceFirstChar { it.uppercase() })
                .replace("{he}", words[0]).replace("{his}", words[1]).replace("{him}", words[2])
        }
    }

    /** The picture of page [page] (from 0) of a story: create/<kind>_<choice>_<boy|girl>_<page>. */
    fun picture(kind: StoryKind, choice: StoryChoice, girl: Boolean, page: Int) =
        "read/en/pictures/create/${kind.id}_${choice.id}_${if (girl) "girl" else "boy"}_$page.webp"

    /** How the child looks in a newly drawn picture: one child, the same on every page. */
    private val CHILD = mapOf(
        false to "cheerful little Indian boy about six years old, with short neat black hair",
        true to "cheerful little Indian girl about six years old, with long black hair in two pigtails",
    )

    /** What the child wears in each kind of story, so a superhero always looks like one. */
    private val OUTFIT = mapOf(
        "hero" to "dressed as a child superhero in a bright red superhero costume with a flowing red cape, a small blue eye mask and a gold star on the chest",
        "space" to "wearing a white and orange child's space suit with a round clear helmet",
        "animal" to "wearing a yellow t-shirt and blue shorts",
        "magic" to "wearing a light green outfit and a little crown of flowers",
    )

    private const val STYLE = "bright cheerful children's picture book illustration, vivid happy colors, soft lighting, " +
        "cute friendly rounded characters, clear simple composition, safe and happy for small children"
    private const val RULES = "every character appears only once, nothing extra, absolutely no text, no letters, " +
        "no words, no writing, no signature, no watermark, no speech bubbles"

    /**
     * What to ask a picture maker to draw for page [page]. It is built only from the fixed choices
     * (kind of story, what it is about, boy or girl), never from the child's name or anything typed.
     */
    fun picturePrompt(kind: StoryKind, choice: StoryChoice, girl: Boolean, page: Int): String? {
        val scene = choice.pictures.getOrNull(page)?.takeIf { it.isNotBlank() } ?: return null
        val child = if (girl) "girl" else "boy"
        val where = scene
            .replace(Regex("(?i)\\ba (cheerful )?little (Indian )?KID\\b"), "the $child")
            .replace(Regex("\\bKID's\\b"), "$child's")
            .replace(Regex("\\bKID\\b"), child)
            .replace(" in a bright cape", "").replace(" in a cape", "").replace(" in a small space suit", "")
        val hero = "The main character is ONE ${CHILD.getValue(girl)}, ${OUTFIT[kind.id].orEmpty()}, drawn the same on every page"
        return "$hero. Scene: $where. $STYLE. $RULES"
    }

    /** The sentences of a page, for reading it aloud one at a time. */
    fun sentencesOf(page: String): List<String> =
        Regex("[^.!?]+[.!?]+[\"”’]?\\s*").findAll(page).map { it.value }.toList().ifEmpty { listOf(page) }
}
