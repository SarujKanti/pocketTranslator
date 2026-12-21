package com.skd.dictionary.utils

/** An answer of the quiz: a picture (or a letter or number), a word under it, and what is said. */
data class QuizAnswer(val symbol: String, val label: String, val say: String)

/** A quiz question. [answers] are in the order of the file: the right one first. */
data class QuizQuestion(val prompt: String, val picture: String, val answers: List<QuizAnswer>) {
    val right: QuizAnswer get() = answers.first()
}

/**
 * A round of the word games. Each age group plays its own games:
 * - Nursery: FIND (hear a word, tap its picture) and PICTURE_POP (pop the balloon with the
 *   picture and word that is said);
 * - LKG: LETTER (pop the letter the word starts with), BUILD and READ with three-letter words;
 * - UKG: POP (pop the written word), BUILD longer words, READ short phrases and RHYME (pop the
 *   word that rhymes).
 * [picture] is the word's picture; in RHYME it is the word to rhyme with instead.
 * [others] are the other balloons' words or letters, or the other pictures; in PICTURE_POP and
 * FIND each is written "picture ~ word".
 */
data class WordRound(val game: String, val word: String, val picture: String, val others: List<String>) {
    /** What the voice says to start the round. */
    val prompt: String
        get() = when (game) {
            ReadGames.POP -> "Feed the frog the word $word!"
            ReadGames.PICTURE_POP -> "Pop the $word!"
            ReadGames.FIND -> "Find the $word!"
            ReadGames.LETTER -> "Feed the monkey the letter that $word starts with!"
            ReadGames.RHYME -> "Which word rhymes with $picture?"
            ReadGames.BUILD -> "Build the word $word."
            ReadGames.FISH -> if (picture.isNotEmpty()) "Catch the fish with the $word!" else "Catch the fish that says $word!"
            ReadGames.MEMORY -> ReadGames.MEMORY_PROMPT
            ReadGames.MISSING -> "Which letter is missing in $word?"
            ReadGames.TRAIN -> "Make the train say: $word."
            ReadGames.PEEK -> "Where is the $word hiding?"
            ReadGames.LETTER_POP -> "Pop the letter that $word starts with!"
            ReadGames.FEED_PICTURE -> "Feed the bunny the $word!"
            ReadGames.COLOUR_POP -> ColourLines.askPop(word)
            ReadGames.COLOUR_PAINT -> ColourLines.askPaint(thing)
            ReadGames.COLOUR_FREE -> ColourLines.askFree(thing)
            else -> ReadGames.READ_PROMPT
        }

    /**
     * In COLOUR_PAINT and COLOUR_FREE, what the picture [word] is called: the last cell of the line, or the
     * picture's own name. [picture] is then its main colour, when not its own.
     */
    val thing: String get() = others.firstOrNull() ?: word

    /** The letters to put in order, for BUILD. */
    val letters: List<String> get() = word.filter { it.isLetter() }.map { it.toString() }

    /** The pieces to put in order: the words of the sentence in TRAIN, the letters otherwise. */
    val pieces: List<String> get() = if (game == ReadGames.TRAIN) word.split(" ").filter { it.isNotBlank() } else letters

    /** In MISSING, where the gap is: the first vowel after the first letter, or the second letter. */
    val gap: Int
        get() = word.indices.firstOrNull { it > 0 && word[it].lowercaseChar() in "aeiou" } ?: 1.coerceAtMost(word.length - 1)

    /** In MEMORY, the pairs: this word and the others, each "picture ~ word". */
    val pairs: List<Pair<String, String>>
        get() = (listOf("$picture ~ $word") + others).map { it.substringBefore("~").trim() to it.substringAfter("~", "").trim() }

    /** What is on the balloon to pop, in the balloon games. */
    val target: String
        get() = when (game) {
            ReadGames.LETTER, ReadGames.LETTER_POP -> word.first { it.isLetter() }.lowercase()
            ReadGames.MISSING -> word[gap].lowercase()
            ReadGames.PICTURE_POP, ReadGames.FEED_PICTURE -> "$picture ~ $word"
            ReadGames.FISH -> if (picture.isNotEmpty()) "$picture ~ $word" else word
            else -> word
        }

    /** What is said for a balloon or a picture: the word of "picture ~ word", or the label itself. */
    fun said(label: String): String = label.substringAfter("~", label).trim()

    /** Everything this round can say. */
    val lines: List<String>
        get() = when (game) {
            ReadGames.COLOUR_POP -> listOf(prompt, word) + others + others.map(ColourLines::notThat)
            ReadGames.COLOUR_PAINT -> listOf(prompt, ColourLines.donePaint(thing), ColourLines.TRY_ANOTHER, ColourLines.PICK_FIRST) +
                Palette.COLOURS.keys.filter { it != "white" }
            ReadGames.COLOUR_FREE -> listOf(prompt, ColourLines.DONE_FREE) + Palette.COLOURS.keys
            else -> wordLines
        }

    private val wordLines: List<String>
        get() = listOf(prompt, word) +
            (if (game == ReadGames.BUILD || game == ReadGames.TRAIN) pieces else emptyList()) +
            (if (game in listOf(ReadGames.LETTER, ReadGames.LETTER_POP, ReadGames.MISSING)) listOf(target) else emptyList()) +
            (if (game == ReadGames.RHYME) listOf(picture) else emptyList()) +
            (if (game == ReadGames.MEMORY) pairs.map { it.second } else emptyList()) +
            (if (game in ReadGames.BALLOONS || game in ReadGames.FEED || game in listOf(ReadGames.FIND, ReadGames.PEEK, ReadGames.MISSING)) others.map { said(it) } else emptyList())
}

/**
 * The quiz and the balloon game of each age group that has them: assets/read/en/quiz/<level>.txt
 * and play/<level>.txt, where <level> is the group's name in lower case ("ukg").
 */
object ReadGames {

    fun level(group: AgeGroup) = group.name.lowercase().replace(" ", "")

    private fun rows(text: String): List<List<String>> = text.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line -> line.split("|").map { it.trim() } }

    fun parseQuiz(text: String): List<QuizQuestion> = rows(text).mapNotNull { row ->
        if (row.size < 4) return@mapNotNull null
        QuizQuestion(row[0], row[1], row.drop(2).map { answer(it) })
    }

    const val POP = "pop"
    const val BUILD = "build"
    const val READ = "read"
    const val PICTURE_POP = "picpop"
    const val FIND = "find"
    const val LETTER = "letter"
    const val RHYME = "rhyme"
    const val FISH = "fish"
    const val MEMORY = "memory"
    const val MISSING = "missing"
    const val TRAIN = "train"
    const val PEEK = "peek"
    const val LETTER_POP = "letterpop"
    const val FEED_PICTURE = "feedpic"
    /** Colour games: pop the balloon of the colour said (Nursery); colour a picture to match (LKG, UKG). */
    const val COLOUR_POP = "colourpop"
    const val COLOUR_PAINT = "paint"
    /** Colouring in any colours (Nursery). */
    const val COLOUR_FREE = "colouring"
    val COLOUR_GAMES = listOf(COLOUR_POP, COLOUR_PAINT, COLOUR_FREE)
    val GAMES = listOf(POP, BUILD, READ, PICTURE_POP, FIND, LETTER, RHYME, FISH, MEMORY, MISSING, TRAIN, PEEK, LETTER_POP, FEED_PICTURE, COLOUR_POP, COLOUR_PAINT, COLOUR_FREE)
    const val MEMORY_PROMPT = "Flip the cards and find the pairs!"

    /** The games that move across the screen: balloons float up and fish swim by. */
    val BALLOONS = listOf(PICTURE_POP, LETTER_POP, FISH)

    /** Each game's name, as shown on its tile and said when it is picked, and its picture. */
    val NAMES = mapOf(
        PICTURE_POP to ("Balloon pop" to "🎈"), FIND to ("Listen and find" to "👂"), FISH to ("Go fishing" to "🎣"),
        MEMORY to ("Memory match" to "🃏"), FEED_PICTURE to ("Feed the bunny" to "🐰"), PEEK to ("Peekaboo" to "🙈"),
        LETTER_POP to ("Letter balloons" to "🔤"), LETTER to ("Hungry monkey" to "🐵"), BUILD to ("Word builder" to "🧱"),
        READ to ("Read and match" to "👀"), MISSING to ("Missing letter" to "❓"), RHYME to ("Rhyme bear" to "🐻"),
        TRAIN to ("Sentence train" to "🚂"), POP to ("Hungry frog" to "🐸"),
        COLOUR_POP to (ColourLines.GAME_POP to "🎨"), COLOUR_PAINT to (ColourLines.GAME_PAINT to "🖍️"),
        COLOUR_FREE to (ColourLines.GAME_FREE to "🖍️"),
    )

    /** Rounds a game is played for: memory boards take longer, so fewer of them. */
    fun roundsOf(game: String) = when (game) {
        MEMORY -> 2
        COLOUR_PAINT, COLOUR_FREE -> 3
        else -> 6
    }

    /** The games where a hungry friend is fed the right word or letter: tapping a still treat is
     *  easier for small fingers than catching a moving balloon. */
    val FEED = listOf(POP, LETTER, RHYME, FEED_PICTURE)
    const val READ_PROMPT = "Read the word, and tap its picture."

    fun parsePlay(text: String): List<WordRound> = rows(text).mapNotNull { row ->
        if (row.size < 2 || row[0] !in GAMES) return@mapNotNull null
        val others = row.getOrNull(3).orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        WordRound(row[0], row[1], row.getOrNull(2).orEmpty(), others)
    }

    /**
     * [count] rounds for one game: a fresh mix each time, taking the kinds of game in turn (so the
     * same kind never comes twice in a row while others are left) and never the same word twice.
     */
    fun mix(rounds: List<WordRound>, count: Int, random: kotlin.random.Random = kotlin.random.Random): List<WordRound> {
        val byGame = rounds.shuffled(random).groupBy { it.game }.mapValues { it.value.toMutableList() }
        val order = byGame.keys.shuffled(random)
        val out = mutableListOf<WordRound>()
        val used = mutableSetOf<String>()
        var turn = 0
        while (out.size < count && byGame.values.any { it.isNotEmpty() }) {
            val list = byGame.getValue(order[turn % order.size])
            turn++
            val next = list.firstOrNull { it.word !in used } ?: list.firstOrNull() ?: continue
            list.remove(next)
            out += next
            used += next.word
        }
        return out
    }

    /** Everything the word games say: each prompt, each word alone, each letter, each other balloon. */
    fun playLines(rounds: List<WordRound>): List<String> =
        (rounds.flatMap { it.lines } + rounds.map { it.game }.distinct().mapNotNull { NAMES[it]?.first }).distinct()

    /** cheers.txt: "when | words" lines, grouped by when ("right", "again", "quiz_done"). */
    fun parseCheers(text: String): Map<String, List<String>> = rows(text)
        .filter { it.size >= 2 && it[1].isNotEmpty() }
        .groupBy({ it[0] }, { it[1] })

    /** "🐱 ~ cat ~ the cat" is shown as 🐱 over "cat" and said "the cat"; the last two may be left out. */
    fun answer(cell: String): QuizAnswer {
        val parts = cell.split("~").map { it.trim() } + listOf("", "")
        val say = parts[2].ifEmpty { parts[1] }.ifEmpty { parts[0] }
        return QuizAnswer(parts[0], parts[1], say)
    }
}
