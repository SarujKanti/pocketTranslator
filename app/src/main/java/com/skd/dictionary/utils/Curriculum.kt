package com.skd.dictionary.utils

import kotlin.random.Random

/** Something to look at and hear. [parts] are lit one by one as [say]'s first lines are spoken. */
data class LessonCard(
    val title: String,
    val picture: String,
    val say: List<String>,
    val line: String = "",
    val parts: List<String> = emptyList()
)

data class CardGroup(val name: String, val cards: List<LessonCard>)

/** One thing to tap in a question; [spoken] is what is said when it is chosen. */
data class Choice(val label: String, val spoken: String = label)

/** A question with one right answer. A [story] is heard before it and is never written out. */
data class Question(
    val ask: String,
    val picture: String,
    val choices: List<Choice>,
    val answer: Int,
    val say: String = ask,
    val story: String = ""
)

/** Tiles to tap in the right order; [tiles] is that order and [extra] are tiles that do not belong. */
data class Round(
    val ask: String,
    val say: String,
    val picture: String,
    val tiles: List<String>,
    val done: String,
    val extra: List<String> = emptyList()
)

/** A screen the app already has that a lesson leads to. */
enum class Link { WRITING, RHYMES, STORIES }

sealed class Task {
    data class Cards(val groups: List<CardGroup>) : Task()
    class Quiz(val make: (Random) -> List<Question>) : Task()
    data class Build(val rounds: List<Round>) : Task()
    data class Open(val link: Link) : Task()
}

data class Lesson(val id: String, val title: String, val about: String, val icon: String, val task: Task)

/** A class's year of English: what it is for, what a grown-up can do at home, and its lessons. */
data class Course(val level: String, val goal: String, val atHome: List<String>, val lessons: List<Lesson>)

/**
 * English for Nursery, LKG and UKG, following a practical progression for Indian preschools built
 * on the ideas of the NCF Foundational Stage 2022: Nursery hears, speaks and recognises; LKG joins
 * letters to sounds and words; UKG blends, reads, understands and writes. It is not an official
 * syllabus.
 */
object Curriculum {

    private const val QUESTIONS = 8

    /** What a phone voice can be given to say for a letter's sound; a close copy, not a recording. */
    private val SOUNDS = mapOf(
        "a" to "aa", "b" to "buh", "c" to "kuh", "d" to "duh", "e" to "eh", "f" to "fuh", "g" to "guh",
        "h" to "huh", "i" to "ih", "j" to "juh", "k" to "kuh", "l" to "luh", "m" to "muh", "n" to "nuh",
        "o" to "aw", "p" to "puh", "q" to "kwuh", "r" to "ruh", "s" to "suh", "t" to "tuh", "u" to "uh",
        "v" to "vuh", "w" to "wuh", "x" to "ks", "y" to "yuh", "z" to "zuh",
        "sh" to "shh", "ch" to "chuh", "th" to "thuh"
    )

    fun sound(part: String): String = SOUNDS[part.lowercase()] ?: part

    /** "cat 🐱, bat 🏏" into cards that are just a word and its picture. */
    private fun words(list: String): List<Pair<String, String>> = list.split(",").map {
        val entry = it.trim()
        entry.substringBeforeLast(' ') to entry.substringAfterLast(' ')
    }

    private fun group(name: String, list: String) =
        CardGroup(name, words(list).map { (word, picture) -> LessonCard(word, picture, listOf(word)) })

    // ── Nursery ──

    private val themes = listOf(
        group("Family", "mother 👩, father 👨, baby 👶, sister 👧, brother 👦"),
        group("Body", "eye 👁️, ear 👂, nose 👃, hand ✋, leg 🦵, head 👤"),
        group("Colours", "red 🔴, blue 🔵, green 🟢, yellow 🟡, black ⚫, white ⚪"),
        group("Fruits", "apple 🍎, banana 🍌, mango 🥭, orange 🍊, grapes 🍇"),
        group("Animals", "cat 🐱, dog 🐶, cow 🐄, hen 🐔, fish 🐟, lion 🦁"),
        group("Classroom", "book 📖, bag 🎒, pen 🖊️, pencil ✏️, chair 🪑").let {
            // There is no emoji for a table, so its card shows the word alone
            it.copy(cards = it.cards + LessonCard("table", "", listOf("table")))
        },
        group("Toys and home", "ball ⚽, doll 🪆, car 🚗, cup ☕, plate 🍽️, bed 🛏️"),
        group("Actions", "run 🏃, walk 🚶, jump 🤸, eat 😋, drink 🥤, sleep 😴")
    )

    private val instructions = words(
        "Stand up 🧍, Sit down 🪑, Clap your hands 👏, Jump up 🤸, Walk slowly 🚶, Touch your nose 👃, " +
            "Wave your hand 👋, Close your eyes 😌"
    ).map { (words, picture) -> LessonCard(words, picture, listOf(words)) }

    private val alphabetWords = words(
        "apple 🍎, ball ⚽, cat 🐱, dog 🐶, egg 🥚, fish 🐟, goat 🐐, hen 🐔, insect 🐛, jug 🏺, kite 🪁, " +
            "lion 🦁, moon 🌙, nest 🪺, orange 🍊, pig 🐷, queen 👸, rain 🌧️, sun ☀️, tap 🚰, umbrella ☂️, " +
            "van 🚐, watch ⌚, box 📦, yak 🐂, zebra 🦓"
    )

    private val letters = ('A'..'Z').toList()

    private val alphabet = letters.mapIndexed { index, letter ->
        val (word, picture) = alphabetWords[index]
        val line = if (letter == 'X') "X is in box" else "$letter is for $word"
        LessonCard("$letter", picture, listOf("$letter", line), line)
    }

    private fun findLetter(random: Random) = letters.shuffled(random).take(QUESTIONS).map { letter ->
        val choices = (letters - letter).shuffled(random).take(3).plus(letter).shuffled(random)
        Question("Find $letter", "🔎", choices.map { Choice("$it") }, choices.indexOf(letter))
    }

    private fun showMe(random: Random): List<Question> {
        // Colours are asked about as colours; the other themes as things
        val things = themes.filter { it.name != "Actions" }.flatMap { group ->
            group.cards.filter { it.picture.isNotEmpty() }.map { group.name to it }
        }.distinctBy { it.second.picture }
        return things.shuffled(random).take(QUESTIONS).map { (theme, card) ->
            val others = things.filter { it.first == theme && it.second != card }.shuffled(random).take(3)
            val choices = others.map { it.second }.plus(card).shuffled(random)
            val ask = if (theme == "Colours") "Show me ${card.title}" else "Show me the ${card.title}"
            Question(ask, "🔊", choices.map { Choice(it.picture, it.title) }, choices.indexOf(card))
        }
    }

    // ── LKG ──

    private val pairs = letters.mapIndexed { index, letter ->
        val (word, picture) = alphabetWords[index]
        val small = letter.lowercaseChar()
        LessonCard("$letter$small", picture, listOf("Capital $letter. Small $letter.", word), "Capital $letter, small $small")
    }

    private val soundCards = letters.mapIndexed { index, letter ->
        val (word, picture) = alphabetWords[index]
        val sound = sound("$letter")
        val where = if (letter == 'X') "at the end of" else "as in"
        LessonCard(
            "$letter${letter.lowercaseChar()}", picture, listOf("$letter says $sound", "$sound. $word"),
            "$letter says /${letter.lowercaseChar()}/, $where $word"
        )
    }

    private fun matchSmall(random: Random) = letters.shuffled(random).take(QUESTIONS).map { capital ->
        val small = capital.lowercaseChar()
        // Letters that look alike are the ones worth telling apart
        val alike = listOf("bdpq", "mnhu", "ij", "vwy", "ce").firstOrNull { small in it }.orEmpty()
        val others = (alike.toList() - small).shuffled(random).plus(('a'..'z').shuffled(random)).filter { it != small }
        val choices = others.distinct().take(3).plus(small).shuffled(random)
        Question(
            "Find the small letter for $capital", "$capital", choices.map { Choice("$it", "${it.uppercaseChar()}") },
            choices.indexOf(small)
        )
    }

    /** c, k and q start words with the same sound, so they are never offered against each other. */
    private fun heard(letter: Char) = if (letter in "CKQ") 'K' else letter

    private fun beginning(random: Random) = (letters - 'X').shuffled(random).take(QUESTIONS).map { letter ->
        // No two of the three may start with the same sound
        val others = (letters - 'X').filter { heard(it) != heard(letter) }.shuffled(random).distinctBy { heard(it) }.take(2)
        val choices = (others + letter).shuffled(random)
        val sound = sound("$letter")
        Question(
            "Which one starts with /${letter.lowercaseChar()}/?", "🔊",
            choices.map { alphabetWords[letters.indexOf(it)] }.map { Choice(it.second, it.first) },
            choices.indexOf(letter), say = "Which one starts with $sound?"
        )
    }

    private val wordGroups = listOf(
        group("Everyday", "bag 👜, cup ☕, box 📦, fan 🌀, bus 🚌, pen 🖊️, hen 🐔, bed 🛏️"),
        group("People and places", "boy 👦, girl 👧, man 👨, home 🏠, shop 🏪, park 🏞️, school 🏫"),
        group("Nature", "sun ☀️, moon 🌙, star ⭐, tree 🌳, leaf 🍃, rain 🌧️, sky 🌤️"),
        group("Food", "rice 🍚, milk 🥛, cake 🍰, egg 🥚, bread 🍞, corn 🌽"),
        CardGroup(
            "Opposites",
            listOf(
                Triple("big", "small", "🐘🐭"), Triple("hot", "cold", "🔥🧊"), Triple("up", "down", "⬆️⬇️"),
                Triple("in", "out", "📥📤"), Triple("day", "night", "🌞🌜")
            ).map { (one, other, picture) -> LessonCard("$one – $other", picture, listOf(one, other)) }
        ),
        group("Actions", "sit 🪑, run 🏃, hop 🐇, clap 👏, sing 🎤, read 📖, play 🤾"),
        group("Describing", "red 🔴, big 🐘, tall 🦒, soft 🧸, wet 💧, happy 😊")
    )

    private fun pictureWord(random: Random): List<Question> {
        val all = wordGroups.filter { it.name != "Opposites" && it.name != "Describing" }
            .flatMap { it.cards }.distinctBy { it.picture }
        return all.shuffled(random).take(QUESTIONS).map { card ->
            val choices = (all - card).shuffled(random).take(2).plus(card).shuffled(random)
            Question(
                "Which word is this?", card.picture, choices.map { Choice(it.title) }, choices.indexOf(card),
                say = "Which word is this?"
            )
        }
    }

    /** A word sounded out and then said: "kuh, aa, tuh, cat". */
    private fun blend(word: String, picture: String, parts: List<String> = word.map { "$it" }) =
        LessonCard(word, picture, parts.map { sound(it) } + word, parts.joinToString(" + ") { "/$it/" }, parts)

    private fun family(name: String, list: String) =
        CardGroup(name, words(list).map { (word, picture) -> blend(word, picture) })

    private val firstWords = listOf(
        family("First words", "cat 🐱, bat 🏏, mat 🟫, pen 🖊️, hen 🐔, pin 📌, sit 🪑, dog 🐶, pot 🍲, sun ☀️, bus 🚌")
    )

    private val missingWords = words(
        "cat 🐱, bat 🏏, fan 🌀, pen 🖊️, hen 🐔, bed 🛏️, pin 📌, pig 🐷, dog 🐶, pot 🍲, sun ☀️, bus 🚌, cup ☕"
    )

    private fun missingLetter(random: Random) = missingWords.shuffled(random).take(QUESTIONS).map { (word, picture) ->
        val vowel = word[1]
        val choices = ("aeiou".toList() - vowel).shuffled(random).take(2).plus(vowel).shuffled(random)
        Question(
            "${word[0]} _ ${word[2]}", picture, choices.map { Choice("$it", sound("$it")) }, choices.indexOf(vowel),
            say = "Which sound is missing in $word?"
        )
    }

    // ── UKG ──

    private val families = listOf(
        family("Short a", "cat 🐱, bat 🏏, mat 🟫, fan 🌀, cap 🧢, bag 👜"),
        family("Short e", "pen 🖊️, hen 🐔, ten 🔟, bed 🛏️, red 🔴, leg 🦵"),
        family("Short i", "pin 📌, sit 🪑, fin 🦈, lip 👄, six 6️⃣, pig 🐷"),
        family("Short o", "dog 🐶, log 🪵, pot 🍲, hot 🔥, top 🔝, fox 🦊"),
        family("Short u", "sun ☀️, cup ☕, bus 🚌, bug 🐛, run 🏃, hut 🛖")
    )

    private val blends = listOf(
        family("Blends", "clap 👏, flag 🚩, frog 🐸, stop 🛑, drum 🥁"),
        CardGroup(
            "Two letters, one sound",
            listOf(
                blend("ship", "🚢", listOf("sh", "i", "p")), blend("shop", "🏪", listOf("sh", "o", "p")),
                blend("chat", "💬", listOf("ch", "a", "t")), blend("thin", "📏", listOf("th", "i", "n")),
                blend("this", "👉", listOf("th", "i", "s"))
            )
        )
    )

    private val sightWords = listOf(
        "I" to "I can run.", "am" to "I am Sam.", "a" to "This is a cat.", "the" to "The sun is hot.",
        "is" to "My bag is big.", "in" to "We play in the park.", "on" to "The cup is on the bed.",
        "it" to "I like it.", "my" to "This is my bag.", "to" to "I go to school.", "we" to "We can sing.",
        "can" to "I can hop.", "see" to "I see a bus.", "go" to "We go home.", "he" to "He is my dad.",
        "she" to "She is my mum."
    ).map { (word, sentence) -> LessonCard(word, "", listOf(word, sentence), sentence) }

    private val sentences = listOf(
        "I am Sam." to "👦", "This is a cat." to "🐱", "I can run." to "🏃", "The sun is hot." to "☀️",
        "I see a red bus." to "🚌", "My bag is big." to "🎒", "We play in the park." to "🏞️"
    )

    private val readCards = sentences.map { (sentence, picture) -> LessonCard(sentence, picture, listOf(sentence)) }

    private val sentenceRounds = sentences.map { (sentence, picture) ->
        Round("Make the sentence", sentence, picture, sentence.removeSuffix(".").split(" "), sentence)
    }

    private fun finishSentence(random: Random): List<Question> {
        val frames = listOf(
            "I see a ___." to words("cat 🐱, dog 🐶, bus 🚌, hen 🐔, fish 🐟, tree 🌳, star ⭐, frog 🐸"),
            "This is a ___." to words("cup ☕, pen 🖊️, bed 🛏️, ball ⚽, kite 🪁, drum 🥁, ship 🚢, flag 🚩"),
        )
        return (0 until QUESTIONS).map { index ->
            val (frame, list) = frames[index % frames.size]
            val (word, picture) = list.shuffled(Random(random.nextInt()))[0]
            val choices = list.map { it.first }.minus(word).shuffled(random).take(2).plus(word).shuffled(random)
            Question(
                frame, picture, choices.map { Choice(it) }, choices.indexOf(word),
                say = "Finish the sentence. " + frame.replace("___", "what")
            )
        }
    }

    private val dictation = words("cat 🐱, sun ☀️, pen 🖊️, pig 🐷, dog 🐶, bus 🚌, hen 🐔, cup ☕").map { (word, picture) ->
        Round(
            "Listen and write the word", word, picture, word.map { "$it" }, word,
            extra = ("abcdefghijklmnopqrstuvwxyz".toList() - word.toList().toSet()).shuffled(Random(word.hashCode()))
                .take(2).map { "$it" }
        )
    }

    private val ordering = listOf(
        "How a tree grows" to listOf("🌰", "🌱", "🪴", "🌳"),
        "How a hen grows" to listOf("🥚", "🐣", "🐥", "🐔"),
        "My morning" to listOf("🛏️", "🪥", "🍽️", "🏫"),
        "A rainy day" to listOf("☁️", "🌧️", "🌈")
    ).map { (name, tiles) -> Round(name, "Put the pictures in order. $name.", "🧩", tiles, "Very good!") }

    private fun comprehension(random: Random): List<Question> {
        fun about(story: String, picture: String, vararg asked: Pair<String, List<String>>) =
            asked.mapIndexed { index, (ask, answers) ->
                // The right answer is written first, then the choices are mixed
                val choices = answers.shuffled(random)
                Question(
                    ask, picture, choices.map { Choice(it) }, choices.indexOf(answers.first()),
                    say = if (index == 0) "$story $ask" else ask, story = story
                )
            }
        return about(
            "Sam has a red ball. He plays with it in the park.", "👦⚽🌳",
            "Who has a ball?" to listOf("Sam", "Mum", "a dog"),
            "What colour is the ball?" to listOf("red", "blue", "green"),
            "Where does Sam play?" to listOf("in the park", "at school", "in the shop")
        ) + about(
            "Meena sees a cat. The cat is sleeping on the bed.", "👧🐱🛏️",
            "Who sees the cat?" to listOf("Meena", "Ravi", "Sam"),
            "What is the cat doing?" to listOf("sleeping", "eating", "running"),
            "Where is the cat?" to listOf("on the bed", "on a tree", "in a box")
        ) + about(
            "Ravi and his father go to the market. They buy sweet mangoes.", "👦👨🥭",
            "Who goes with Ravi?" to listOf("his father", "his sister", "his teacher"),
            "Where do they go?" to listOf("to the market", "to the park", "to school"),
            "What do they buy?" to listOf("mangoes", "a cake", "milk")
        )
    }

    // ── The three years ──

    private val nursery = Course(
        "nursery",
        "Feel at home with English sounds and everyday words, through play. No long word lists to read or write yet.",
        listOf(
            "Say a letter and a thing: \"A is for apple. Can you say apple?\"",
            "Play \"Show me\": \"Show me something red.\"",
            "Give little instructions: \"Stand up\", \"Sit down\", \"Clap your hands\".",
            "Finish with a short rhyme or story."
        ),
        listOf(
            Lesson("abc", "Meet the alphabet", "Capital letters A to Z with pictures", "🔤", Task.Cards(listOf(CardGroup("A to Z", alphabet)))),
            Lesson("find", "Find the letter", "Hear a capital letter and tap it", "🔎", Task.Quiz(::findLetter)),
            Lesson("words", "Picture words", "Listen and say: family, colours, animals and more", "🖼️", Task.Cards(themes)),
            Lesson("show", "Show me", "Listen and tap the right picture", "👉", Task.Quiz(::showMe)),
            Lesson("do", "Listen and do", "Stand up, sit down, clap your hands", "👏", Task.Cards(listOf(CardGroup("Do it", instructions)))),
            Lesson("rhymes", "Songs and rhymes", "Sing along", "🎵", Task.Open(Link.RHYMES)),
            Lesson("stories", "Story time", "Listen to a short story", "📚", Task.Open(Link.STORIES))
        )
    )

    private val lkg = Course(
        "lkg",
        "Join letters to their sounds, and begin to know and make simple words.",
        listOf(
            "Show both forms: \"This is capital B, this is small b.\"",
            "Teach the sound, not only the name: \"B says /b/, as in ball.\"",
            "Ask: \"Which starts with /b/: ball, sun or apple?\"",
            "Trace the letter in the air, then on paper."
        ),
        listOf(
            Lesson("pairs", "Big and small letters", "Aa to Zz", "🔠", Task.Cards(listOf(CardGroup("Aa to Zz", pairs)))),
            Lesson("match", "Match Aa", "Find the small letter", "🧩", Task.Quiz(::matchSmall)),
            Lesson("sounds", "Letter sounds", "B says /b/, as in ball", "🔊", Task.Cards(listOf(CardGroup("Sounds", soundCards)))),
            Lesson("begins", "Starting sounds", "Which one starts with /b/?", "👂", Task.Quiz(::beginning)),
            Lesson("groups", "Word groups", "Food, nature, opposites and more", "🗂️", Task.Cards(wordGroups)),
            Lesson("picture", "Picture and word", "Match a word to its picture", "🖼️", Task.Quiz(::pictureWord)),
            Lesson("cvc", "First little words", "/c/ + /a/ + /t/ makes cat", "🐱", Task.Cards(firstWords)),
            Lesson("missing", "Missing letter", "Fill the gap in c _ t", "❓", Task.Quiz(::missingLetter)),
            Lesson("trace", "Trace the letters", "Capital and small letters", "✏️", Task.Open(Link.WRITING)),
            Lesson("rhymes", "Songs and rhymes", "Sing along", "🎵", Task.Open(Link.RHYMES))
        )
    )

    private val ukg = Course(
        "ukg",
        "Start to read and write: blend sounds, read familiar words and short sentences, and say simple ideas.",
        listOf(
            "Say each sound slowly, then push them together: /c/ /a/ /t/, cat.",
            "Read together: \"I see a cat.\" Ask your child to find the word cat.",
            "After a story ask: \"Who? What? Where?\"",
            "Let your child say a sentence about a picture, then write one word of it."
        ),
        listOf(
            Lesson("families", "Word families", "Blend short a, e, i, o and u words", "🔡", Task.Cards(families)),
            Lesson("blends", "Blends", "clap, frog, ship and chat", "🐸", Task.Cards(blends)),
            Lesson("sight", "Sight words", "I, am, the, we, can, see", "👀", Task.Cards(listOf(CardGroup("Sight words", sightWords)))),
            Lesson("read", "Read a sentence", "Short sentences with pictures", "📖", Task.Cards(listOf(CardGroup("Sentences", readCards)))),
            Lesson("make", "Make a sentence", "Put the words in order", "🧱", Task.Build(sentenceRounds)),
            Lesson("finish", "Finish the sentence", "I see a ___.", "✅", Task.Quiz(::finishSentence)),
            Lesson("dictation", "Listen and write", "Simple dictation with letter tiles", "📝", Task.Build(dictation)),
            Lesson("order", "Put in order", "Which picture comes first?", "🔢", Task.Build(ordering)),
            Lesson("answer", "Listen and answer", "Who? What? Where?", "🙋", Task.Quiz(::comprehension)),
            Lesson("stories", "Story time", "Read-aloud stories", "📚", Task.Open(Link.STORIES))
        )
    )

    val courses = listOf(nursery, lkg, ukg)

    fun course(classIndex: Int): Course = courses[classIndex.coerceIn(0, courses.lastIndex)]
}
