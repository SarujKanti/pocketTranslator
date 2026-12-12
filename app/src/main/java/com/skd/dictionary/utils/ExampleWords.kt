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

    val hindi = parse(
        """
        अ: अजगर 🐍
        आ: आम 🥭
        इ: इंजन 🚂
        ई: ईंट 🧱
        उ: उल्लू 🦉
        ऊ: ऊन 🧶
        ऋ: ऋषि 🧘
        ए: एड़ी 🦶
        ऐ: ऐनक 👓
        ओ: ओस 💧
        औ: औरत 👩
        क: कबूतर 🕊️
        ख: खरगोश 🐰
        ग: गाय 🐄
        घ: घड़ी ⏰
        च: चम्मच 🥄
        छ: छतरी 🌂
        ज: जहाज़ 🚢
        झ: झंडा 🚩
        ट: टमाटर 🍅
        ठ: ठेला 🛒
        ड: डमरू 🥁
        ढ: ढोल 🪘
        त: तरबूज़ 🍉
        थ: थाली 🍽️
        द: दरवाज़ा 🚪
        ध: धनुष 🏹
        न: नल 🚰
        प: पतंग 🪁
        फ: फूल 🌸
        ब: बतख़ 🦆
        भ: भालू 🐻
        म: मछली 🐟
        य: यान 🚀
        र: रेल 🚆
        ल: लड़का 👦
        व: वन 🌳
        श: शेर 🦁
        स: सेब 🍎
        ह: हाथी 🐘
        """
    )

    val marathi = parse(
        """
        अ: अननस 🍍
        आ: आंबा 🥭
        इ: इमारत 🏢
        ई: ईगल 🦅
        उ: उंट 🐪
        ऊ: ऊन 🧶
        ऋ: ऋषी 🧘
        ए: एक 1️⃣
        ऐ: ऐनक 👓
        ओ: ओठ 👄
        औ: औषध 💊
        अं: अंगठी 💍
        ॲ: ॲपल 🍎
        ऑ: ऑक्टोपस 🐙
        क: कलिंगड 🍉
        ख: खेकडा 🦀
        ग: गाय 🐄
        घ: घर 🏠
        च: चमचा 🥄
        छ: छत्री 🌂
        ज: जहाज 🚢
        झ: झाड 🌳
        ट: टोपी 🧢
        ड: डमरू 🥁
        ढ: ढग ☁️
        त: तराजू ⚖️
        द: दार 🚪
        ध: धनुष्य 🏹
        न: नाव ⛵
        प: पतंग 🪁
        फ: फूल 🌸
        ब: बदक 🦆
        भ: भोपळा 🎃
        म: मासा 🐟
        य: यान 🚀
        र: रेल्वे 🚆
        ल: लिंबू 🍋
        व: वाघ 🐯
        श: शंख 🐚
        स: सफरचंद 🍎
        ह: हत्ती 🐘
        """
    )

    /** Tamil consonants are listed with their dot (pulli), so the key carries it too. */
    val tamil = parse(
        """
        அ: அணில் 🐿️
        ஆ: ஆடு 🐐
        இ: இலை 🍃
        ஈ: ஈ 🪰
        உ: உடை 👕
        ஊ: ஊசி 💉
        எ: எலி 🐭
        ஏ: ஏரி 🏞️
        ஐ: ஐந்து 🖐️
        ஒ: ஒட்டகம் 🐪
        ஓ: ஓநாய் 🐺
        ஔ: ஔடதம் 💊
        க்: கிளி 🦜
        ச்: சங்கு 🐚
        ஞ்: ஞாயிறு 🌞
        ட்: டம்ளர் 🥛
        த்: தட்டு 🍽️
        ந்: நத்தை 🐌
        ப்: பறவை 🐦
        ம்: மயில் 🦚
        ய்: யானை 🐘
        ர்: ரோஜா 🌹
        ல்: லாரி 🚚
        வ்: வாத்து 🦆
        ஜ: ஜாடி 🏺
        ஸ: ஸ்கூல் 🏫
        """
    )
}
