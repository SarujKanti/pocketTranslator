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
    /** What the voice says to start the round, in the language being read. */
    val prompt: String
        get() = when (game) {
            ReadGames.COLOUR_POP -> ColourLines.askPop(word)
            ReadGames.COLOUR_PAINT -> ColourLines.askPaint(thing)
            ReadGames.COLOUR_FREE -> ColourLines.askFree(thing)
            else -> ReadGames.promptFor(ReadLanguage.code, game, word, picture)
        }

    /**
     * In COLOUR_PAINT and COLOUR_FREE, what the picture [word] is called: the last cell of the line, or the
     * picture's own name. [picture] is then its main colour, when not its own.
     */
    val thing: String get() = others.firstOrNull() ?: word

    /** The letters to put in order, for BUILD: in Hindi and Telugu each letter keeps its vowel sign. */
    val letters: List<String> get() = Aksharas.split(word)

    /** The pieces to put in order: the words of the sentence in TRAIN, the letters otherwise. */
    val pieces: List<String> get() = if (game == ReadGames.TRAIN) word.split(" ").filter { it.isNotBlank() } else letters

    /** In MISSING, where the gap is: the first vowel after the first letter, or the second letter. */
    val gap: Int
        get() = if (Aksharas.isIndic(word)) 1.coerceAtMost(letters.size - 1)
        else word.indices.firstOrNull { it > 0 && word[it].lowercaseChar() in "aeiou" } ?: 1.coerceAtMost(word.length - 1)

    /** In MEMORY, the pairs: this word and the others, each "picture ~ word". */
    val pairs: List<Pair<String, String>>
        get() = (listOf("$picture ~ $word") + others).map { it.substringBefore("~").trim() to it.substringAfter("~", "").trim() }

    /** What is on the balloon to pop, in the balloon games. */
    val target: String
        get() = when (game) {
            ReadGames.LETTER, ReadGames.LETTER_POP ->
                if (Aksharas.isIndic(word)) word.trim().first().toString() else word.first { it.isLetter() }.lowercase()
            ReadGames.MISSING -> if (Aksharas.isIndic(word)) letters[gap] else word[gap].lowercase()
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

    fun level(group: AgeGroup) = group.key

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
    /** The games left off the word games menu: painting pictures has a card of its own on Home. */
    val IN_COLOURING = listOf(COLOUR_PAINT, COLOUR_FREE)
    val GAMES = listOf(POP, BUILD, READ, PICTURE_POP, FIND, LETTER, RHYME, FISH, MEMORY, MISSING, TRAIN, PEEK, LETTER_POP, FEED_PICTURE, COLOUR_POP, COLOUR_PAINT, COLOUR_FREE)
    val MEMORY_PROMPT: String get() = promptFor(ReadLanguage.code, MEMORY, "", "")

    /** What starts a round of [game], in the language with folder [code]. */
    fun promptFor(code: String, game: String, word: String, picture: String): String = when (code) {
        "hi" -> when (game) {
            POP -> "मेंढक को शब्द $word खिलाओ!"
            PICTURE_POP -> "$word वाला गुब्बारा फोड़ो!"
            FIND -> "$word ढूँढो!"
            LETTER -> "बंदर को वह अक्षर खिलाओ, जिससे $word शुरू होता है!"
            RHYME -> "किस शब्द की तुक $picture से मिलती है?"
            BUILD -> "शब्द $word बनाओ।"
            FISH -> if (picture.isNotEmpty()) "$word वाली मछली पकड़ो!" else "वह मछली पकड़ो जिस पर $word लिखा है!"
            MEMORY -> "कार्ड पलटो और जोड़ियाँ ढूँढो!"
            MISSING -> "$word में कौन सा अक्षर छूट गया है?"
            TRAIN -> "रेलगाड़ी में लिखो: $word।"
            PEEK -> "$word कहाँ छिपा है?"
            LETTER_POP -> "वह अक्षर फोड़ो, जिससे $word शुरू होता है!"
            FEED_PICTURE -> "खरगोश को $word खिलाओ!"
            else -> "शब्द पढ़ो, और उसकी तस्वीर छुओ।"
        }
        "te" -> when (game) {
            POP -> "కప్పకు $word అనే పదం తినిపించు!"
            PICTURE_POP -> "$word బుడగను పగలగొట్టు!"
            FIND -> "$word ఎక్కడ ఉందో చూపించు!"
            LETTER -> "$word ఏ అక్షరంతో మొదలవుతుందో, ఆ అక్షరాన్ని కోతికి తినిపించు!"
            RHYME -> "$picture తో ఏ పదం ప్రాస కలుస్తుంది?"
            BUILD -> "$word అనే పదాన్ని కట్టు."
            FISH -> if (picture.isNotEmpty()) "$word ఉన్న చేపను పట్టు!" else "$word అని రాసి ఉన్న చేపను పట్టు!"
            MEMORY -> "కార్డులు తిప్పి, జతలు కనిపెట్టు!"
            MISSING -> "$word లో ఏ అక్షరం లేదు?"
            TRAIN -> "రైలు పెట్టెల్లో ఇలా రాయి: $word."
            PEEK -> "$word ఎక్కడ దాక్కుంది?"
            LETTER_POP -> "$word ఏ అక్షరంతో మొదలవుతుందో, ఆ బుడగను పగలగొట్టు!"
            FEED_PICTURE -> "కుందేలుకు $word తినిపించు!"
            else -> "పదం చదివి, దాని బొమ్మను తాకు."
        }
        else -> when (game) {
            POP -> "Feed the frog the word $word!"
            PICTURE_POP -> "Pop the $word!"
            FIND -> "Find the $word!"
            LETTER -> "Feed the monkey the letter that $word starts with!"
            RHYME -> "Which word rhymes with $picture?"
            BUILD -> "Build the word $word."
            FISH -> if (picture.isNotEmpty()) "Catch the fish with the $word!" else "Catch the fish that says $word!"
            MEMORY -> "Flip the cards and find the pairs!"
            MISSING -> "Which letter is missing in $word?"
            TRAIN -> "Make the train say: $word."
            PEEK -> "Where is the $word hiding?"
            LETTER_POP -> "Pop the letter that $word starts with!"
            FEED_PICTURE -> "Feed the bunny the $word!"
            else -> "Read the word, and tap its picture."
        }
    }

    /** The short hint under a game's picture, in the language being read; null means the app's English hint. */
    fun hint(game: String): String? = when (ReadLanguage.code) {
        "hi" -> mapOf(
            POP to "मुझे शब्द खिलाओ!", LETTER to "मुझे पहला अक्षर खिलाओ!", RHYME to "तुक वाला शब्द ढूँढो!",
            FIND to "सुनो, फिर छुओ", BUILD to "शब्द बनाओ", FISH to "पकड़ो!", MEMORY to "जोड़ियाँ ढूँढो",
            MISSING to "छूटा अक्षर भरो", TRAIN to "शब्द क्रम से छुओ", PEEK to "कौन छिपा है?",
            LETTER_POP to "पहला अक्षर फोड़ो", FEED_PICTURE to "खरगोश को खिलाओ", READ to "पढ़ो, फिर छुओ",
        )[game]
        "te" -> mapOf(
            POP to "నాకు పదం తినిపించు!", LETTER to "నాకు మొదటి అక్షరం తినిపించు!", RHYME to "ప్రాస పదం కనిపెట్టు!",
            FIND to "విను, తర్వాత తాకు", BUILD to "పదం కట్టు", FISH to "పట్టు!", MEMORY to "జతలు కనిపెట్టు",
            MISSING to "తప్పిన అక్షరం నింపు", TRAIN to "మాటలను వరుసగా తాకు", PEEK to "ఎవరు దాక్కున్నారు?",
            LETTER_POP to "మొదటి అక్షరం పగలగొట్టు", FEED_PICTURE to "కుందేలుకు తినిపించు", READ to "చదివి, తర్వాత తాకు",
        )[game]
        else -> null
    }

    /** The games that move across the screen: balloons float up and fish swim by. */
    val BALLOONS = listOf(PICTURE_POP, LETTER_POP, FISH)

    /** Each game's name, as shown on its tile and said when it is picked, and its picture. */
    val NAMES: Map<String, Pair<String, String>>
        get() = when (ReadLanguage.code) {
            "hi" -> mapOf(
                PICTURE_POP to ("गुब्बारा फोड़ो" to "🎈"), FIND to ("सुनो और ढूँढो" to "👂"), FISH to ("मछली पकड़ो" to "🎣"),
                MEMORY to ("जोड़ी मिलाओ" to "🃏"), FEED_PICTURE to ("खरगोश को खिलाओ" to "🐰"), PEEK to ("लुका-छिपी" to "🙈"),
                LETTER_POP to ("अक्षर गुब्बारे" to "🔤"), LETTER to ("भूखा बंदर" to "🐵"), BUILD to ("शब्द बनाओ" to "🧱"),
                READ to ("पढ़ो और मिलाओ" to "👀"), MISSING to ("छूटा अक्षर" to "❓"), RHYME to ("तुक वाला भालू" to "🐻"),
                TRAIN to ("शब्द रेलगाड़ी" to "🚂"), POP to ("भूखा मेंढक" to "🐸"),
            )
            "te" -> mapOf(
                PICTURE_POP to ("బుడగలు" to "🎈"), FIND to ("విని చూపించు" to "👂"), FISH to ("చేపలు పట్టు" to "🎣"),
                MEMORY to ("జతలు కలుపు" to "🃏"), FEED_PICTURE to ("కుందేలుకు తినిపించు" to "🐰"), PEEK to ("దాగుడుమూతలు" to "🙈"),
                LETTER_POP to ("అక్షర బుడగలు" to "🔤"), LETTER to ("ఆకలి కోతి" to "🐵"), BUILD to ("పదం కట్టు" to "🧱"),
                READ to ("చదివి కలుపు" to "👀"), MISSING to ("తప్పిన అక్షరం" to "❓"), RHYME to ("ప్రాస ఎలుగుబంటి" to "🐻"),
                TRAIN to ("పదాల రైలు" to "🚂"), POP to ("ఆకలి కప్ప" to "🐸"),
            )
            else -> ENGLISH_NAMES
        }

    private val ENGLISH_NAMES = mapOf(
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
    val READ_PROMPT: String get() = promptFor(ReadLanguage.code, READ, "", "")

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
