package com.skd.dictionary.utils

import kotlin.random.Random

/** Numbers as they are said: 0 to 100. */
object NumberWords {
    private val ONES = listOf(
        "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
    )
    private val TENS = listOf("", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")

    fun of(n: Int): String = when {
        n < 20 -> ONES[n]
        n == 100 -> "one hundred"
        n % 10 == 0 -> TENS[n / 10]
        else -> TENS[n / 10] + "-" + ONES[n % 10]
    }

    /** For the times tables as Indian children chant them: "two threes are six". */
    fun plural(n: Int): String = when (n) {
        1 -> "ones"
        2 -> "twos"
        3 -> "threes"
        4 -> "fours"
        5 -> "fives"
        6 -> "sixes"
        7 -> "sevens"
        8 -> "eights"
        9 -> "nines"
        10 -> "tens"
        else -> of(n) + "s"
    }
}

/** A thing to count, with its name for one and for many. */
data class Countable(val picture: String, val one: String, val many: String)

/**
 * One round of a number game. [prompt] is said and shown; [sum] is a sum shown under the
 * pictures ("2 + 3 = ?"); [groups] are groups of [thing] to show (one number each); [answers] are
 * the buttons, the right one being [right]; [said] is said for each answer when it is tapped;
 * [after] is said when the right answer is found.
 */
data class NumberRound(
    val game: String,
    val prompt: String,
    val answers: List<String>,
    val right: Int,
    val said: List<String>,
    val after: String,
    val thing: Countable? = null,
    val groups: List<Int> = emptyList(),
    val sum: String = "",
    /** Count: the pictures are tapped one by one, and each tap says the next number. */
    val tapToCount: Boolean = false,
    /** Compare: the groups themselves are the answers. */
    val groupsAreAnswers: Boolean = false,
    /** Take away: how many of the last group fly away. */
    val takeAway: Int = 0,
    /** A row of numbers with a gap ("4, 5, _ , 7"), shown as the cars of a train. */
    val train: List<String> = emptyList(),
)

/**
 * The number games of the Numbers tab, by age group, following the Indian pre-school syllabus
 * (NCF Foundational Stage, state pre-school outcomes, CBSE-school LKG and UKG maths):
 * - Nursery (3-4): count objects to 5, then 10; find a number to 10; which group has more;
 * - LKG (4-5): count to 20; what comes after, before and between (to 20); bigger and smaller;
 *   adding with pictures (to 9); number names to 10;
 * - UKG (5-6): numbers to 100; after, before and between; adding and taking away within 10;
 *   bigger, smaller or equal ( > < = ); times tables of 2 to 5; number names to 20.
 * The number chart, tracing and the times tables to learn are screens of their own.
 */
object NumberGames {

    const val COUNT = "count"
    const val FIND = "find"
    const val MORE = "more"
    const val NEXT = "next"
    const val ADD = "add"
    const val TAKE = "take"
    const val SIGN = "sign"
    const val NAMES = "names"
    const val TABLES = "tables"
    /** Screens to learn with, not rounds to play. */
    const val CHART = "chart"
    const val TRACE = "trace"
    const val TABLE_CHART = "tablechart"

    val THINGS = listOf(
        Countable("🍎", "apple", "apples"), Countable("⭐", "star", "stars"), Countable("🎈", "balloon", "balloons"),
        Countable("🐟", "fish", "fish"), Countable("🌸", "flower", "flowers"), Countable("🐥", "chick", "chicks"),
        Countable("🚗", "car", "cars"), Countable("🍌", "banana", "bananas"), Countable("🐞", "ladybird", "ladybirds"),
        Countable("🍪", "cookie", "cookies"),
    )

    /** Each age group's tiles, in order: the screens to learn with first, then the games. */
    val TILES: Map<String, List<String>> = mapOf(
        "nursery" to listOf(CHART, TRACE, COUNT, FIND, MORE),
        "lkg" to listOf(CHART, TRACE, COUNT, NEXT, MORE, ADD, NAMES),
        "ukg" to listOf(CHART, TABLE_CHART, NEXT, ADD, TAKE, SIGN, TABLES, NAMES),
    )

    /** The name and picture of each tile, and the name is said when it is tapped. */
    val NAMES_OF: Map<String, Pair<String, String>> = mapOf(
        CHART to ("Number chart" to "🔢"), TRACE to ("Write numbers" to "✏️"), COUNT to ("Count with me" to "🍎"),
        FIND to ("Find the number" to "🔍"), MORE to ("Which has more?" to "⚖️"), NEXT to ("What comes next?" to "🚂"),
        ADD to ("Let's add" to "➕"), TAKE to ("Take away" to "➖"), SIGN to ("Big or small?" to "🐊"),
        TABLES to ("Tables quiz" to "✖️"), TABLE_CHART to ("Times tables" to "📋"), NAMES to ("Number names" to "🔤"),
    )

    /** What [n] is made of, as UKG learns place value: "4 tens + 2 ones". */
    fun tensAndOnes(n: Int): String {
        val tens = n / 10
        val ones = n % 10
        return listOfNotNull(
            if (tens > 0) "$tens ${if (tens == 1) "ten" else "tens"}" else null,
            if (ones > 0) "$ones ${if (ones == 1) "one" else "ones"}" else null,
        ).joinToString(" + ")
    }

    /** The highest number each age group works with. */
    fun top(level: String) = when (level) {
        "nursery" -> 10
        "lkg" -> 20
        else -> 100
    }

    /** The numbers to trace: 1 to 10 for Nursery, 1 to 20 for LKG. */
    fun traceTop(level: String) = if (level == "nursery") 10 else 20

    /** The times tables UKG learns: 2 and 3 as the syllabus has it, and 4 and 5 to go further. */
    val TABLES_LEARNT = listOf(2, 3, 4, 5)

    const val ROUNDS = 6

    fun rounds(level: String, game: String, random: Random = Random, isNew: (String) -> Boolean = { true }): List<NumberRound> {
        val out = mutableListOf<NumberRound>()
        val seen = mutableSetOf<String>()
        var tries = 0
        while (out.size < ROUNDS && tries < 200) {
            tries++
            // The rounds get a little harder as the game goes on
            val r = round(level, game, out.size, random)
            val k = key(r)
            // A question the child has had before is used only when no new one turns up
            if ((isNew(k) || tries > 120) && seen.add(k)) out += r
        }
        return out
    }

    /** What makes a round the same question as another, for remembering which were asked. */
    fun key(r: NumberRound): String = r.game + "|" + r.prompt + "|" + r.sum + "|" + r.train + "|" + r.groups

    private fun pick(random: Random) = THINGS[random.nextInt(THINGS.size)]

    /** [count] answer numbers: [right] and others near it, inside [range], in a fresh order. */
    fun choices(right: Int, range: IntRange, count: Int, random: Random): List<Int> {
        val near = (right - 3..right + 3).filter { it in range && it != right }.shuffled(random)
        val far = range.filter { it != right && it !in near }.shuffled(random)
        return (listOf(right) + (near + far).take(count - 1)).shuffled(random)
    }

    fun round(level: String, game: String, step: Int, random: Random = Random): NumberRound = when (game) {
        COUNT -> count(level, step, random)
        FIND -> find(level, random)
        MORE -> more(level, step, random)
        NEXT -> next(level, step, random)
        ADD -> add(level, step, random)
        TAKE -> take(step, random)
        SIGN -> sign(random)
        TABLES -> tables(random)
        NAMES -> names(level, random)
        else -> error("not a round game: $game")
    }

    private fun answerRound(game: String, prompt: String, right: Int, options: List<Int>, after: String, build: NumberRound.() -> NumberRound = { this }) =
        NumberRound(
            game, prompt, options.map { it.toString() }, options.indexOf(right), options.map { NumberWords.of(it) }, after,
        ).build()

    private fun count(level: String, step: Int, random: Random): NumberRound {
        val most = when (level) {
            "nursery" -> if (step < 3) 5 else 10
            "lkg" -> if (step < 3) 10 else 20
            else -> 20
        }
        val n = random.nextInt(if (most > 10) 8 else 1, most + 1)
        val thing = pick(random)
        val options = choices(n, 1..most, 3, random)
        return answerRound(COUNT, "How many ${thing.many}?", n, options,
            "${NumberWords.of(n).cap()} ${if (n == 1) thing.one else thing.many}!") {
            copy(thing = thing, groups = listOf(n), tapToCount = true)
        }
    }

    private fun find(level: String, random: Random): NumberRound {
        val n = random.nextInt(1, top(level) + 1)
        val options = choices(n, 1..top(level), 4, random)
        return answerRound(FIND, "Find the number ${NumberWords.of(n)}!", n, options, "${NumberWords.of(n).cap()}!")
    }

    private fun more(level: String, step: Int, random: Random): NumberRound {
        val most = if (level == "nursery") 5 else 10
        var a = random.nextInt(1, most + 1)
        var b = random.nextInt(1, most + 1)
        while (a == b) b = random.nextInt(1, most + 1)
        if (level == "nursery" && step < 3) {
            // Nursery starts with groups easy to tell apart
            a = random.nextInt(1, 3)
            b = random.nextInt(4, 6)
            if (random.nextBoolean()) a = b.also { b = a }
        }
        val thing = pick(random)
        val askMore = level == "nursery" || random.nextBoolean()
        val right = if (askMore == (a > b)) 0 else 1
        val word = if (askMore) "more" else "fewer"
        val prompt = "Which side has $word ${thing.many}?"
        val winner = if (right == 0) a else b
        return NumberRound(
            MORE, prompt, listOf(a.toString(), b.toString()), right,
            listOf(NumberWords.of(a), NumberWords.of(b)),
            "Yes! ${NumberWords.of(winner).cap()} is $word.",
            thing = thing, groups = listOf(a, b), groupsAreAnswers = true,
        )
    }

    private fun next(level: String, step: Int, random: Random): NumberRound {
        val top = if (level == "lkg") 20 else 100
        val kind = when (step % 3) {
            0 -> "after"
            1 -> "before"
            else -> "between"
        }
        val n = random.nextInt(2, top)
        val row = when (kind) {
            "after" -> listOf(n - 1, n, n + 1, n + 2)
            "before" -> listOf(n, n + 1, n + 2, n + 3)
            else -> listOf(n - 1, n, n + 1)
        }.filter { it in 1..top }
        // The gap: the number after the first ones, before the last ones, or between two
        val gapAt = when (kind) {
            "after" -> 2
            "before" -> 0
            else -> 1
        }.coerceAtMost(row.lastIndex)
        val right = row[gapAt]
        val prompt = when (kind) {
            "after" -> "What comes after ${NumberWords.of(row[gapAt - 1])}?"
            "before" -> "What comes before ${NumberWords.of(row[1])}?"
            else -> "What comes between ${NumberWords.of(row[0])} and ${NumberWords.of(row[2])}?"
        }
        val options = choices(right, 1..top, 3, random)
        return answerRound(NEXT, prompt, right, options, "${NumberWords.of(right).cap()}!") {
            copy(train = row.mapIndexed { i, v -> if (i == gapAt) "?" else v.toString() })
        }
    }

    private fun add(level: String, step: Int, random: Random): NumberRound {
        val most = if (level == "lkg") (if (step < 3) 5 else 9) else 10
        val total = random.nextInt(2, most + 1)
        val a = random.nextInt(1, total)
        val b = total - a
        val thing = pick(random)
        val options = choices(total, 1..most + 2, 3, random)
        val prompt = "How many ${thing.many} in all?"
        return answerRound(ADD, prompt, total, options,
            "${NumberWords.of(a).cap()} plus ${NumberWords.of(b)} is ${NumberWords.of(total)}!") {
            copy(thing = thing, groups = listOf(a, b), sum = "$a + $b = ?")
        }
    }

    private fun take(step: Int, random: Random): NumberRound {
        val most = if (step < 3) 6 else 10
        val start = random.nextInt(2, most + 1)
        val gone = random.nextInt(1, start)
        val left = start - gone
        val thing = pick(random)
        val options = choices(left, 0..most, 3, random)
        val prompt = "How many ${thing.many} are left?"
        return answerRound(TAKE, prompt, left, options,
            "${NumberWords.of(start).cap()} take away ${NumberWords.of(gone)} is ${NumberWords.of(left)}!") {
            copy(thing = thing, groups = listOf(start), sum = "$start − $gone = ?", takeAway = gone)
        }
    }

    const val SIGN_PROMPT = "Which sign goes in the middle?"
    /** Joins the parts of a line that is said one recorded part after another. */
    const val PAUSE = " | "
    const val COUNT_TAP = "Tap each one to count."
    const val BIGGER = ">"
    const val SMALLER = "<"
    const val EQUAL = "="

    private fun sign(random: Random): NumberRound {
        val a = random.nextInt(1, 21)
        val b = if (random.nextInt(5) == 0) a else random.nextInt(1, 21)
        val right = when {
            a > b -> BIGGER
            a < b -> SMALLER
            else -> EQUAL
        }
        val signs = listOf(BIGGER, SMALLER, EQUAL)
        val said = listOf("is bigger than", "is smaller than", "is equal to")
        return NumberRound(
            SIGN, SIGN_PROMPT, signs, signs.indexOf(right), said,
            // Said in three parts, each recorded once: "twelve" "is bigger than" "seven"
            listOf(NumberWords.of(a), said[signs.indexOf(right)], NumberWords.of(b)).joinToString(PAUSE),
            sum = "$a  ?  $b",
        )
    }

    private fun tables(random: Random): NumberRound {
        val table = TABLES_LEARNT[random.nextInt(TABLES_LEARNT.size)]
        val times = random.nextInt(1, 11)
        val total = table * times
        val options = choices(total, 1..50, 3, random).let { opts ->
            // Wrong answers from the same table look right at a glance, which is the point
            val sameTable = (1..10).map { it * table }.filter { it != total }.shuffled(random).take(2)
            (listOf(total) + sameTable).shuffled(random).takeIf { it.size == 3 } ?: opts
        }
        val thing = pick(random)
        return answerRound(TABLES, "${NumberWords.of(table).cap()} times ${NumberWords.of(times)}?", total, options,
            tableLine(table, times)) {
            copy(thing = thing, groups = List(times) { table }, sum = "$table × $times = ?")
        }
    }

    /** How Indian classrooms chant a times table: "Two threes are six." ("Two ones is two.") */
    fun tableLine(table: Int, times: Int): String =
        "${NumberWords.of(table).cap()} ${NumberWords.plural(times)} ${if (times == 1) "is" else "are"} ${NumberWords.of(table * times)}."

    private fun names(level: String, random: Random): NumberRound {
        val top = if (level == "lkg") 10 else 20
        val n = random.nextInt(1, top + 1)
        val options = choices(n, 1..top, 3, random)
        // Half the time the number is shown and its name is picked; otherwise the other way round
        return if (random.nextBoolean()) NumberRound(
            NAMES, "Which word says ${n}?", options.map { NumberWords.of(it) }, options.indexOf(n),
            options.map { NumberWords.of(it) }, "${NumberWords.of(n).cap()}!", sum = n.toString(),
        ) else NumberRound(
            NAMES, "Which number is ${NumberWords.of(n)}?", options.map { it.toString() }, options.indexOf(n),
            options.map { NumberWords.of(it) }, "${NumberWords.of(n).cap()}!", sum = NumberWords.of(n),
        )
    }

    private fun String.cap() = replaceFirstChar { it.uppercase() }

    /** What a tile says when it opens, before its first round. */
    fun intro(game: String): String = NAMES_OF[game]?.first ?: game
}
