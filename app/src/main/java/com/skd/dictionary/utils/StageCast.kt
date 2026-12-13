package com.skd.dictionary.utils

/**
 * Who and what to show on the little stage above a story or poem while a part of it is read.
 * The words of the part are matched against a list of characters and things, each drawn as an
 * emoji, in the order they come in the sentence.
 */
object StageCast {

    /** A word (or the start of one) in the text, and the picture that stands for it. */
    private val pictures: List<Pair<Regex, String>> = listOf(
        "billy goats?|goats?|kids?" to "🐐", "troll" to "👹", "bridge" to "🌉",
        "crows?" to "🐦", "fox(es)?" to "🦊", "cheese" to "🧀", "grapes?" to "🍇",
        "mouse|mice" to "🐭", "lions?" to "🦁", "hare" to "🐇", "rabbits?|bunny" to "🐰",
        "tortoise|turtle" to "🐢", "ants?" to "🐜", "doves?" to "🕊️", "grasshopper" to "🦗",
        "dogs?|puppy" to "🐶", "bones?" to "🦴", "cats?|kitten|pussy" to "🐱",
        "little red hen|hens?|chicks?" to "🐔", "pigs?" to "🐷", "wolf|wolves" to "🐺",
        "sheep|lambs?" to "🐑", "cows?" to "🐮", "horse" to "🐴", "ducks?|ducklings?" to "🦆",
        "swans?" to "🦢", "goose|geese" to "🦆", "frogs?" to "🐸", "spider" to "🕷️",
        "bees?" to "🐝", "birds?" to "🐦", "fish(es)?" to "🐟", "crocodiles?" to "🐊",
        "monkeys?" to "🐒", "elephant" to "🐘", "bear|teddy" to "🧸", "owl" to "🦉",
        "shepherd boy|boys?|jack|johnny|peter|paul|son|sons" to "👦",
        "little red riding hood|girls?|daughter|jill|mary|margery|miss muffet" to "👧",
        "grandma|old woman" to "👵", "grandpa|old man" to "👴", "mother|mummy|mama|wife" to "👩",
        "farmer|father|papa|man|men|shoemaker|cobbler|cap seller|woodcutter|sailor" to "👨",
        "baby" to "👶", "king|emperor|duke|midas" to "🤴", "queen|princess" to "👸",
        "fairy" to "🧚", "elves|elf" to "🧝", "children|people|villagers|everyone|soldiers" to "👫",
        "egg|eggs" to "🥚", "gold|golden|coins?" to "💰", "trees?|forest|woods?" to "🌳",
        "flowers?|garden" to "🌸", "seeds?|plant" to "🌱", "wheat|corn" to "🌾", "bread" to "🍞",
        "pot|porridge" to "🍲", "gingerbread" to "🍪", "caps?|hats?" to "🎩", "nuts?" to "🥜",
        "carrots?" to "🥕", "apples?" to "🍎", "banana" to "🍌", "cake" to "🍰",
        "pebbles?|stones?" to "⚫", "water|drink|thirsty" to "💧", "river|sea|stream|pond|lake" to "🌊",
        "rain|raining|shower" to "🌧️", "sun|sunny|morning" to "☀️", "moon" to "🌙",
        "stars?|twinkle" to "⭐", "rainbow" to "🌈", "snow|winter" to "❄️", "wind|blow|blew" to "💨",
        "houses?|home|palace" to "🏠", "school" to "🏫", "boat|ship" to "⛵", "bus" to "🚌",
        "car|cars" to "🚗", "clock" to "🕰️", "bells?" to "🔔", "shoes?|shoe" to "👞",
        "heart" to "❤️", "song|sing|sang|singing" to "🎵", "clothes|cloth" to "👘",
        "wall" to "🧱", "hill" to "⛰️", "basket" to "🧺", "bucket|pail|well" to "💧",
        "fingers?|hands?|clap" to "👏", "toes|feet" to "🦶", "head|eyes|nose|mouth|ears?" to "🙂",
        "happy|smile" to "😊", "sad|cry|cried" to "😢", "sleep|asleep|slept|bed" to "😴",
    ).map { (words, picture) -> Regex("\\b($words)\\b", RegexOption.IGNORE_CASE) to picture }

    /** Up to [most] pictures for [words], in the order they appear, each once. */
    fun castFor(words: String, most: Int = 3): List<String> = namedCastFor(words, most).map { it.first }

    /** Like [castFor], with each picture the word of [words] it stands for, to say when it is tapped. */
    fun namedCastFor(words: String, most: Int = 3): List<Pair<String, String>> {
        val found = mutableListOf<Triple<Int, String, String>>()
        for ((pattern, picture) in pictures) {
            val match = pattern.find(words) ?: continue
            found += Triple(match.range.first, picture, match.value.lowercase())
        }
        return found.sortedBy { it.first }.distinctBy { it.second }.take(most).map { it.second to it.third }
    }

    /** The place a story or poem happens in, from all of its words. */
    fun sceneFor(words: String): Scene {
        val w = words.lowercase()
        fun has(vararg list: String) = list.count { Regex("\\b$it\\b").containsMatchIn(w) }
        return when {
            has("star", "stars", "twinkle", "night", "moon", "dark", "sleep") >= 2 -> Scene.NIGHT
            has("river", "sea", "boat", "stream", "pond", "lake", "swim", "sailor", "fish") >= 2 -> Scene.WATER
            has("forest", "woods", "tree", "trees", "jungle", "grapes") >= 2 -> Scene.FOREST
            else -> Scene.MEADOW
        }
    }

    /** True when the part happens at night, whatever the place. */
    fun isNight(words: String) = Regex("\\b(night|dark|moon|stars?|sleep|asleep)\\b", RegexOption.IGNORE_CASE)
        .containsMatchIn(words)

    enum class Scene { MEADOW, FOREST, WATER, NIGHT }
}
