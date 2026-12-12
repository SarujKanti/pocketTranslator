package com.skd.dictionary.utils

/**
 * Words that start with each letter, shown with a picture once the letter has been played.
 * A letter with no easy word (some have none) just gets the letter said.
 */
object ExampleWords {

    /** Reads "letter: word picture, word picture" lines, the picture being an emoji. */
    private fun parse(text: String): Map<String, List<Example>> = text.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .associate { line ->
            val glyph = line.substringBefore(':').trim()
            glyph to line.substringAfter(':').split(",").map {
                val entry = it.trim()
                Example(entry.substringBeforeLast(' ').trim(), entry.substringAfterLast(' '))
            }
        }

    /** Words the speech engine would read wrongly, with how to say them. */
    private val respelt = mapOf("Xmas tree" to "Ex mas tree", "Yo-yo" to "yo yo")

    val english = parse(
        """
        A: Apple 🍎, Aeroplane ✈️
        B: Ball ⚽, Balloon 🎈
        C: Cat 🐱, Car 🚗
        D: Drum 🥁, Dog 🐶
        E: Elephant 🐘, Egg 🥚
        F: Fish 🐟, Flower 🌸
        G: Grapes 🍇, Giraffe 🦒
        H: House 🏠, Horse 🐴
        I: Ice cream 🍦, Island 🏝️
        J: Juice 🧃, Jeep 🚙
        K: Kite 🪁, Key 🔑
        L: Lion 🦁, Lemon 🍋
        M: Mango 🥭, Monkey 🐵
        N: Nut 🥜, Nose 👃
        O: Orange 🍊, Owl 🦉
        P: Parrot 🦜, Pizza 🍕
        Q: Queen 👸
        R: Rabbit 🐰, Rainbow 🌈
        S: Sun 🌞, Star ⭐
        T: Tiger 🐯, Train 🚆
        U: Umbrella 🌂, Unicorn 🦄
        V: Van 🚐, Violin 🎻
        W: Watch ⌚, Whale 🐳
        X: Xmas tree 🎄
        Y: Yacht ⛵, Yo-yo 🪀
        Z: Zebra 🦓
        """
    ).mapValues { (_, words) ->
        words.map { word -> respelt[word.word]?.let { word.copy(spoken = it) } ?: word }
    }
}
