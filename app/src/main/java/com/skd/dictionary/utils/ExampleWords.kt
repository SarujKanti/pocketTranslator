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

    /** How many words are shown each time a letter is finished. */
    private const val SHOWN = 2

    /** After a letter is finished this many times, its words start again from the first. */
    private const val TIMES = 10

    /** The words to show the [time]th time (from 1) a letter is finished. */
    fun forTime(words: List<Example>, time: Int): List<Example> {
        val first = Math.floorMod(time - 1, TIMES) * SHOWN
        return List(minOf(SHOWN, words.size)) { words[(first + it) % words.size] }
    }

    /** Words the speech engine would read wrongly, with how to say them. */
    private val respelt = mapOf("Xmas" to "Ex mas", "Yo-yo" to "yo yo")

    /**
     * Twenty words for a letter, two for each of its ten turns. X and Z have fewer: there are not
     * twenty words a child would know that have a picture.
     */
    val english = parse(
        """
        A: Apple 🍎, Aeroplane ✈️, Ant 🐜, Ambulance 🚑, Anchor ⚓, Astronaut 🧑‍🚀, Alligator 🐊, Avocado 🥑, Axe 🪓, Alarm clock ⏰, Angel 👼, Artist 🧑‍🎨, Auto rickshaw 🛺, Arm 💪, Alien 👽, Accordion 🪗, Aubergine 🍆, Arrow ➡️, Art 🎨, Apartment 🏢
        B: Ball ⚽, Balloon 🎈, Banana 🍌, Bear 🐻, Bee 🐝, Bird 🐦, Boat 🚤, Book 📖, Bus 🚌, Butterfly 🦋, Bell 🔔, Bed 🛏️, Baby 👶, Bread 🍞, Bag 👜, Bicycle 🚲, Brush 🖌️, Bucket 🪣, Broccoli 🥦, Bat 🦇
        C: Cat 🐱, Car 🚗, Cake 🎂, Cow 🐄, Crab 🦀, Camel 🐪, Carrot 🥕, Cup ☕, Clock 🕰️, Cloud ☁️, Crown 👑, Camera 📷, Candle 🕯️, Chair 🪑, Cherry 🍒, Chick 🐤, Corn 🌽, Coconut 🥥, Computer 💻, Candy 🍬
        D: Drum 🥁, Dog 🐶, Duck 🦆, Deer 🦌, Dolphin 🐬, Dinosaur 🦕, Dragon 🐉, Doll 🪆, Door 🚪, Diamond 💎, Doughnut 🍩, Dress 👗, Dice 🎲, Doctor 🧑‍⚕️, Dove 🕊️, Diya 🪔, Dart 🎯, Drop 💧, Donkey 🫏, Desert 🏜️
        E: Elephant 🐘, Egg 🥚, Eagle 🦅, Ear 👂, Eye 👁️, Earth 🌍, Engine 🚂, Envelope ✉️, Eight 8️⃣, Elf 🧝, Elevator 🛗, Evergreen tree 🌲, Earphones 🎧, Exercise 🏋️, Electric plug 🔌, Email 📧, Eyeglasses 👓, Evening 🌆, Ewe 🐑, Emergency light 🚨
        F: Fish 🐟, Flower 🌸, Frog 🐸, Fox 🦊, Fire 🔥, Flag 🚩, Foot 🦶, Fork 🍴, Feather 🪶, Flamingo 🦩, Fries 🍟, Fountain ⛲, Football 🏈, Fire engine 🚒, Farmer 🧑‍🌾, Factory 🏭, Fireworks 🎆, Family 👨‍👩‍👧, Fairy 🧚, Flute 🪈
        G: Grapes 🍇, Giraffe 🦒, Goat 🐐, Guitar 🎸, Gift 🎁, Ghost 👻, Gorilla 🦍, Globe 🌐, Gloves 🧤, Garlic 🧄, Girl 👧, Grandma 👵, Grandpa 👴, Guard 💂, Gear ⚙️, Goal 🥅, Golf ⛳, Glass of milk 🥛, Green apple 🍏, Goose 🪿
        H: House 🏠, Horse 🐴, Hat 🎩, Heart ❤️, Hen 🐔, Hippo 🦛, Honey 🍯, Hammer 🔨, Hand ✋, Helicopter 🚁, Hamburger 🍔, Hedgehog 🦔, Hospital 🏥, Hotel 🏨, Headphones 🎧, Hut 🛖, Hibiscus 🌺, Helmet ⛑️, Hourglass ⏳, Hook 🪝
        I: Ice cream 🍦, Island 🏝️, Ice 🧊, Insect 🐛, Iguana 🦎, Idea 💡, Ice skate ⛸️, Infant 👶, Injection 💉, Ink pen 🖋️, Index finger ☝️, Inbox 📥, Ice hockey 🏒, ID card 🪪, Information ℹ️, Imp 👿, Ivy 🌿, Infinity ♾️, Instrument 🎺, Invitation 💌
        J: Juice 🧃, Jeep 🚙, Jet 🛩️, Jacket 🧥, Jeans 👖, Jar 🫙, Jellyfish 🪼, Jigsaw 🧩, Joker 🃏, Joystick 🕹️, Juggler 🤹, Judge 🧑‍⚖️, Jug 🏺, Jewel 💎, Jaguar 🐆, Jasmine 🌼, Jungle 🌴, Jump 🤸, Jogging 🏃, Japan 🗾
        K: Kite 🪁, Key 🔑, Kangaroo 🦘, King 🤴, Koala 🐨, Kitten 🐈, Kiwi 🥝, Knife 🔪, Keyboard ⌨️, Kettle 🫖, Kiss 💋, Knot 🪢, Kimono 👘, Karate 🥋, Kayak 🛶, Kid 🧒, Knitting 🧶, Knight ♞, Kneel 🧎, Kitchen 🍳
        L: Lion 🦁, Lemon 🍋, Leaf 🍃, Lantern 🏮, Lollipop 🍭, Lobster 🦞, Llama 🦙, Leopard 🐆, Ladybird 🐞, Ladder 🪜, Lock 🔒, Laptop 💻, Leg 🦵, Lips 👄, Lizard 🦎, Lotus 🪷, Letter 💌, Lightning ⚡, Luggage 🧳, Log 🪵
        M: Mango 🥭, Monkey 🐵, Moon 🌙, Mouse 🐭, Milk 🥛, Mushroom 🍄, Mountain ⛰️, Map 🗺️, Magnet 🧲, Mirror 🪞, Mask 🎭, Money 💰, Motorbike 🏍️, Melon 🍈, Mailbox 📬, Microphone 🎤, Mosquito 🦟, Mermaid 🧜‍♀️, Medal 🏅, Moose 🫎
        N: Nut 🥜, Nose 👃, Nest 🪺, Night 🌃, Nine 9️⃣, Needle 🪡, Necklace 📿, Notebook 📓, Newspaper 📰, Noodles 🍜, Nurse 🧑‍⚕️, Nail 💅, Necktie 👔, Ninja 🥷, Note 🎵, Net 🥅, Numbers 🔢, New 🆕, Nib ✒️, Neighbourhood 🏘️
        O: Orange 🍊, Owl 🦉, Octopus 🐙, Onion 🧅, Ox 🐂, Otter 🦦, Orangutan 🦧, One 1️⃣, Oil drum 🛢️, Ocean 🌊, Olive 🫒, Office 🏢, Oyster 🦪, Ogre 👹, Organ 🎹, Orbit 🪐, Old man 👴, Open hands 👐, Omelette 🍳, Outbox 📤
        P: Parrot 🦜, Pizza 🍕, Pig 🐷, Panda 🐼, Penguin 🐧, Peacock 🦚, Pencil ✏️, Pineapple 🍍, Pumpkin 🎃, Piano 🎹, Pear 🍐, Peach 🍑, Popcorn 🍿, Police car 🚓, Puzzle 🧩, Palm tree 🌴, Pen 🖊️, Pot 🍲, Parachute 🪂, Planet 🪐
        Q: Queen 👸, Question ❓, Quill 🪶, Quail 🐦, Quiet 🤫, Queue 🚶, Quiz 📝, Quack 🦆, Quartz 💎, Quiche 🥧, Queen bee 🐝, Quartet 🎻, Quick 🏃, Quarter moon 🌓, Quote 💬, Quiver 🏹, Quarter 🪙, Queen's crown 👑, Queen's castle 🏰, Queen's ring 💍
        R: Rabbit 🐰, Rainbow 🌈, Rocket 🚀, Robot 🤖, Ring 💍, Rose 🌹, Rat 🐀, Rooster 🐓, Rhino 🦏, Rain 🌧️, Radio 📻, Rice 🍚, Ruler 📏, Rickshaw 🛺, Raccoon 🦝, Ribbon 🎀, Road 🛣️, Rock 🪨, Railway track 🛤️, Running 🏃
        S: Sun 🌞, Star ⭐, Snake 🐍, Ship 🚢, Sheep 🐑, Strawberry 🍓, Spider 🕷️, Snowman ⛄, Shoe 👟, Socks 🧦, Spoon 🥄, Swan 🦢, Squirrel 🐿️, School 🏫, Scissors ✂️, Snail 🐌, Shell 🐚, Shirt 👕, Sandwich 🥪, Scooter 🛴
        T: Tiger 🐯, Train 🚆, Tree 🌳, Tomato 🍅, Turtle 🐢, Telephone ☎️, Tent ⛺, Truck 🚚, Tractor 🚜, Teddy bear 🧸, Tooth 🦷, Tongue 👅, Trophy 🏆, Trumpet 🎺, Taxi 🚕, Tap 🚰, Tea 🍵, Tie 👔, Toothbrush 🪥, Turkey 🦃
        U: Umbrella 🌂, Unicorn 🦄, Uncle 👨, Up arrow ⬆️, Urn ⚱️, UFO 🛸, Upside down 🙃, Umpire 🧑‍⚖️, Utensils 🍴, Universe 🌌, Unlock 🔓, University 🎓, Unhappy 😞, Udon 🍜, Uranus 🪐, Uniform 🥋, U-turn ↩️, Ukulele 🪕, Underground train 🚇, Uphill 🚵
        V: Van 🚐, Violin 🎻, Volcano 🌋, Volleyball 🏐, Vegetables 🥗, Vest 🦺, Violet 🟣, Video game 🎮, Vase 🏺, Village 🏘️, Vampire 🧛, Victory ✌️, Video camera 📹, Vitamin 💊, Volume 🔊, Vehicle 🚘, Voice 🗣️, Vine 🌿, Vote 🗳️, Vet 🧑‍⚕️
        W: Watch ⌚, Whale 🐳, Watermelon 🍉, Wolf 🐺, Worm 🪱, Window 🪟, Wheel 🛞, Water 🚰, Wave 🌊, Wand 🪄, Wheelchair 🦽, Witch 🧙‍♀️, Wizard 🧙‍♂️, Web 🕸️, Waffle 🧇, Wallet 👛, Wind 🌬️, Wrench 🔧, Writing ✍️, Wood 🪵
        X: Xmas tree 🎄, X-ray 🩻, Xylophone 🎶, X mark ❌, Xmas gift 🎁, Xmas star 🌟, Xmas bell 🔔, Xmas sock 🧦, X-ray fish 🐠, Xerus 🐿️
        Y: Yacht ⛵, Yo-yo 🪀, Yak 🐂, Yarn 🧶, Yam 🍠, Yogurt 🥣, Yellow heart 💛, Yawn 🥱, Yoga 🧘, Yummy 😋, Yes ✅, Yolk 🍳, Yen 💴, Yin yang ☯️, Yard 🏡, Year 📅, Yelling 🗣️, Youngster 🧒, Yellow circle 🟡, Yellow square 🟨
        Z: Zebra 🦓, Zero 0️⃣, Zip 🤐, Zoo 🦁, Zigzag 〰️, Zucchini 🥒, Zzz 💤, Zombie 🧟, Zebu 🐂, Zodiac ♈, Zookeeper 🧑‍🌾, Zen 🧘, Zinnia 🌼, Zoom 🔍, Zap ⚡, Zebra crossing 🚸
        """
    ).mapValues { (_, words) ->
        words.map { word ->
            val said = respelt.entries.fold(word.word) { text, (from, to) -> text.replace(from, to) }
            if (said == word.word) word else word.copy(spoken = said)
        }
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
        अँ: अँगूठी 💍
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

    val telugu = parse(
        """
        అ: అమ్మ 👩
        ఆ: ఆవు 🐄
        ఇ: ఇల్లు 🏠
        ఈ: ఈగ 🪰
        ఉ: ఉడుత 🐿️
        ఋ: ఋషి 🧘
        ఎ: ఎలుక 🐭
        ఏ: ఏనుగు 🐘
        ఐ: ఐదు 🖐️
        ఒ: ఒంటె 🐪
        ఓ: ఓడ 🚢
        ఔ: ఔషధం 💊
        క: కప్ప 🐸
        ఖ: ఖడ్గం 🗡️
        గ: గంట 🔔
        ఘ: ఘటం 🏺
        చ: చేప 🐟
        ఛ: ఛత్రి 🌂
        జ: జింక 🦌
        ట: టమాట 🍅
        డ: డప్పు 🥁
        ఢ: ఢంకా 🪘
        త: తాబేలు 🐢
        ద: దీపం 🪔
        ధ: ధనుస్సు 🏹
        న: నక్క 🦊
        ప: పాము 🐍
        ఫ: ఫలం 🍎
        బ: బంతి ⚽
        భ: భవనం 🏢
        మ: మామిడి 🥭
        య: యంత్రం ⚙️
        ర: రైలు 🚆
        ల: లాంతరు 🏮
        వ: వంకాయ 🍆
        శ: శంఖం 🐚
        స: సింహం 🦁
        హ: హంస 🦢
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

    val kannada = parse(
        """
        ಅ: ಅಮ್ಮ 👩
        ಆ: ಆನೆ 🐘
        ಇ: ಇಲಿ 🐭
        ಈ: ಈಜು 🏊
        ಉ: ಉಂಗುರ 💍
        ಊ: ಊಟ 🍽️
        ಋ: ಋಷಿ 🧘
        ಎ: ಎಲೆ 🍃
        ಏ: ಏಡಿ 🦀
        ಐ: ಐದು 🖐️
        ಒ: ಒಂಟೆ 🐪
        ಓ: ಓದು 📖
        ಔ: ಔಷಧ 💊
        ಅಂ: ಅಂಗಿ 👕
        ಕ: ಕಪ್ಪೆ 🐸
        ಖ: ಖಡ್ಗ 🗡️
        ಗ: ಗಡಿಯಾರ ⏰
        ಘ: ಘಂಟೆ 🔔
        ಚ: ಚಂದ್ರ 🌙
        ಛ: ಛತ್ರಿ 🌂
        ಜ: ಜಿಂಕೆ 🦌
        ಟ: ಟೊಮೆಟೊ 🍅
        ಡ: ಡೋಲು 🥁
        ತ: ತೆಂಗಿನಕಾಯಿ 🥥
        ದ: ದ್ರಾಕ್ಷಿ 🍇
        ಧ: ಧ್ವಜ 🚩
        ನ: ನಾಯಿ 🐶
        ಪ: ಪಕ್ಷಿ 🐦
        ಬ: ಬಸ್ 🚌
        ಭ: ಭೂಮಿ 🌍
        ಮ: ಮರ 🌳
        ಯ: ಯಂತ್ರ ⚙️
        ರ: ರೈಲು 🚆
        ಲ: ಲಿಂಬೆ 🍋
        ವ: ವಿಮಾನ ✈️
        ಶ: ಶಂಖ 🐚
        ಸ: ಸೇಬು 🍎
        ಹ: ಹಸು 🐄
        """
    )

    val bengali = parse(
        """
        অ: অজগর 🐍
        আ: আম 🥭
        ই: ইঁদুর 🐭
        ঈ: ঈগল 🦅
        উ: উট 🐪
        ঊ: ঊষা 🌅
        ঋ: ঋষি 🧘
        এ: এক 1️⃣
        ঐ: ঐরাবত 🐘
        ও: ওষুধ 💊
        ঔ: ঔষধ 💊
        ক: কলম 🖊️
        খ: খরগোশ 🐰
        গ: গরু 🐄
        ঘ: ঘর 🏠
        চ: চাঁদ 🌙
        ছ: ছাতা 🌂
        জ: জাহাজ 🚢
        ঝ: ঝড় 🌪️
        ট: টাকা 💰
        ড: ডিম 🥚
        ঢ: ঢোল 🥁
        ত: তালা 🔒
        থ: থালা 🍽️
        দ: দরজা 🚪
        ধ: ধান 🌾
        ন: নৌকা ⛵
        প: পাখি 🐦
        ফ: ফুল 🌸
        ব: বই 📖
        ভ: ভালুক 🐻
        ম: মাছ 🐟
        র: রাজা 🤴
        ল: লঙ্কা 🌶️
        শ: শাঁখ 🐚
        স: সূর্য ☀️
        হ: হাতি 🐘
        """
    )

    val gujarati = parse(
        """
        અ: અનાનસ 🍍
        આ: આંબો 🥭
        ઇ: ઇમારત 🏢
        ઈ: ઈંડું 🥚
        ઉ: ઉંદર 🐭
        ઊ: ઊંટ 🐪
        ઋ: ઋષિ 🧘
        એ: એક 1️⃣
        ઓ: ઓશીકું 🛏️
        ઔ: ઔષધ 💊
        અં: અંગૂઠો 👍
        ક: કબૂતર 🕊️
        ખ: ખિસકોલી 🐿️
        ગ: ગાય 🐄
        ઘ: ઘર 🏠
        ચ: ચકલી 🐦
        છ: છત્રી 🌂
        જ: જહાજ 🚢
        ઝ: ઝાડ 🌳
        ટ: ટામેટું 🍅
        ડ: ડમરું 🥁
        ઢ: ઢોલ 🥁
        ત: તરબૂચ 🍉
        થ: થાળી 🍽️
        દ: દરવાજો 🚪
        ધ: ધનુષ્ય 🏹
        ન: નળ 🚰
        પ: પતંગ 🪁
        ફ: ફૂલ 🌸
        બ: બતક 🦆
        ભ: ભમરો 🐝
        મ: માછલી 🐟
        ર: રેલગાડી 🚆
        લ: લીંબુ 🍋
        વ: વાઘ 🐯
        શ: શિયાળ 🦊
        સ: સફરજન 🍎
        હ: હાથી 🐘
        """
    )

    val urdu = parse(
        """
        ا: اونٹ 🐪
        ب: بطخ 🦆
        پ: پتنگ 🪁
        ت: تربوز 🍉
        ٹ: ٹماٹر 🍅
        ج: جہاز 🚢
        چ: چڑیا 🐦
        خ: خرگوش 🐰
        د: درخت 🌳
        ڈ: ڈھول 🥁
        ر: ریل 🚆
        ز: زیبرا 🦓
        س: سیب 🍎
        ش: شیر 🦁
        ص: صابن 🧼
        ط: طوطا 🦜
        ع: عینک 👓
        غ: غبارہ 🎈
        ف: فیل 🐘
        ق: قلم 🖊️
        ک: کتاب 📖
        گ: گائے 🐄
        ل: لیموں 🍋
        م: مچھلی 🐟
        ن: ناک 👃
        و: وہیل 🐳
        ہ: ہاتھی 🐘
        """
    )
}
