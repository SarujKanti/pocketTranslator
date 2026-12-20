package com.skd.dictionary.utils

/** One reading level of the Read tab, with the titles listed for it. */
data class AgeGroup(
    val name: String,
    val ages: String,
    val stories: List<String>,
    val poems: List<String>,
    /** The level's key for its game files ("nursery", "lkg", "ukg"); the shown name may be in another script. */
    val key: String = name.lowercase().replace(" ", "")
)

/**
 * The titles on the Read tab, as listed in "Word Bloom: Age-wise Stories & Poems".
 *
 * Only the titles are here. A title's text is a file in the assets named after it, for example
 * assets/read/en/story/the_thirsty_crow.txt; a title without a file is shown as coming soon.
 * Add only text the app may publish: many of these works are still under copyright.
 */
object ReadingCatalogue {

    /** File names of titles in other scripts, read from each language's titles.txt. */
    private val ids = mutableMapOf<String, String>()
    private val loaded = mutableMapOf<String, List<AgeGroup>>()

    /** The file name, without ".txt", that holds the text of [title]. */
    fun slug(title: String): String = ids[title] ?: title.lowercase()
        .replace("'", "")
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')

    private fun titles(list: String) = list.trimIndent().lines()

    /**
     * The levels of the language with folder [code]. English is listed here in the code; other
     * languages list theirs in assets/read/<code>/titles.txt:
     *
     *     == nursery | 3–4 | नर्सरी
     *     story: the_thirsty_crow = प्यासा कौआ
     *     poem: machli_jal_ki_rani = मछली जल की रानी
     *
     * The part before "=" is the file name, the part after it is the title shown.
     */
    fun groupsFor(context: android.content.Context, code: String): List<AgeGroup> {
        if (code == ReadLanguage.ENGLISH) return groups
        loaded[code]?.let { return it }
        val text = try {
            context.assets.open("read/$code/titles.txt").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            return groups
        }
        val result = mutableListOf<AgeGroup>()
        var name = ""
        var key = ""
        var ages = ""
        var stories = mutableListOf<String>()
        var poems = mutableListOf<String>()
        fun close() {
            if (name.isNotEmpty()) result += AgeGroup(name, ages, stories, poems, key)
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("==")) {
                close()
                val parts = line.removePrefix("==").split("|").map { it.trim() }
                key = parts[0].lowercase().replace(" ", "")
                ages = parts.getOrElse(1) { "" }
                name = parts.getOrNull(2)?.takeIf { it.isNotEmpty() } ?: parts[0]
                stories = mutableListOf()
                poems = mutableListOf()
                continue
            }
            val kind = line.substringBefore(":").trim()
            val rest = line.substringAfter(":")
            val id = rest.substringBefore("=").trim()
            val title = rest.substringAfter("=").trim()
            if (id.isEmpty() || title.isEmpty()) continue
            ids[title] = id
            if (kind == "story") stories += title else if (kind == "poem") poems += title
        }
        close()
        return result.ifEmpty { groups }.also { loaded[code] = it }
    }

    val groups: List<AgeGroup> = listOf(
        AgeGroup(
            "Nursery", "3–4",
            stories = titles(
                """
                The Thirsty Crow
                The Lion and the Mouse
                The Clever Rabbit
                The Greedy Dog
                The Hare and the Tortoise
                The Fox and the Grapes
                The Ant and the Dove
                The Little Red Hen
                The Three Little Pigs
                The Little Rabbit
                The Kind Elephant
                The Lost Duckling
                The Sleepy Bear
                The Little Seed
                The Busy Bee
                The Moon and the Little Owl
                The Two Goats
                The Kind Squirrel
                The Sun and the Wind
                The Little Lost Star
                """
            ),
            poems = titles(
                """
                Twinkle, Twinkle, Little Star
                Baa Baa Black Sheep
                Johnny Johnny Yes Papa
                Rain, Rain, Go Away
                Humpty Dumpty
                Jack and Jill
                Hickory Dickory Dock
                Little Miss Muffet
                One, Two, Buckle My Shoe
                Mary Had a Little Lamb
                Hey Diddle Diddle
                Little Bo-Peep
                Hot Cross Buns
                Pussy Cat, Pussy Cat
                Little Boy Blue
                Polly Put the Kettle On
                Star Light, Star Bright
                Jack Be Nimble
                Diddle, Diddle, Dumpling
                Round and Round the Garden
                """
            )
        ),
        AgeGroup(
            "LKG", "4–5",
            stories = titles(
                """
                The Boy Who Cried Wolf
                The Golden Egg
                The Cap Seller and the Monkeys
                The Clever Fox
                The Monkey and the Crocodile
                The Goose That Laid the Golden Eggs
                The Ugly Duckling
                The Gingerbread Man
                The Elves and the Shoemaker
                Little Red Riding Hood
                Goldilocks and the Three Bears
                The Enormous Turnip
                The Fox and the Stork
                Chicken Little
                The Bear and the Two Friends
                The Peacock and the Crane
                The Tortoise and the Two Ducks
                The Honest Woodcutter
                The Crab and Its Mother
                The Frog and the Ox
                """
            ),
            poems = titles(
                """
                Five Little Ducks
                Old MacDonald Had a Farm
                The Wheels on the Bus
                Incy Wincy Spider
                Head, Shoulders, Knees and Toes
                If You're Happy and You Know It
                Pat-a-Cake
                Here We Go Round the Mulberry Bush
                One, Two, Three, Four, Five
                Two Little Dicky Birds
                Three Little Kittens
                Hickety Pickety, My Black Hen
                Little Jack Horner
                Pease Porridge Hot
                The Muffin Man
                This Little Piggy
                Doctor Foster
                Sing a Song of Sixpence
                Old Mother Hubbard
                Little Tommy Tucker
                """
            )
        ),
        AgeGroup(
            "UKG", "5–6",
            stories = titles(
                """
                The Three Billy Goats Gruff
                The Town Mouse and the Country Mouse
                The Fox and the Crow
                King Midas and the Golden Touch
                The Shepherd Boy
                The Ant and the Grasshopper
                The Bundle of Sticks
                The Magic Porridge Pot
                The Emperor's New Clothes
                The Boy and the Nut
                Belling the Cat
                The Milkmaid and Her Pail
                Jack and the Beanstalk
                The Bremen Town Musicians
                Androcles and the Lion
                The Princess and the Pea
                Stone Soup
                Birbal's Khichdi
                The Elephants and the Mice
                The Four Friends
                """
            ),
            poems = titles(
                """
                A Sailor Went to Sea
                Row, Row, Row Your Boat
                Ring-a-Ring o' Roses
                The Grand Old Duke of York
                Good Morning, Sun
                Cobbler, Cobbler
                London Bridge Is Falling Down
                Ten Little Fingers
                Teddy Bear, Teddy Bear
                See-Saw, Margery Daw
                Simple Simon
                The North Wind Doth Blow
                Mary, Mary, Quite Contrary
                Wee Willie Winkie
                Rub-a-Dub-Dub
                Lavender's Blue
                The Owl and the Pussycat
                Over in the Meadow
                Thirty Days Hath September
                Bed in Summer
                """
            )
        ),
        /* Class 1 to Class 5 are held back for the next release; remove the comment marks to add them.
        AgeGroup(
            "Class 1", "6–7",
            stories = titles(
                """
                The Three Little Pigs
                The Bubble, the Straw and the Shoe
                Lalu and Peelu
                Mittu and the Yellow Mango
                Sundari
                The Tiger and the Mosquito
                Anandi's Rainbow
                The Tailor and His Friend
                The Thirsty Crow
                The Clever Rabbit and the Lion
                """
            ),
            poems = titles(
                """
                A Happy Child
                After a Bath
                One Little Kitten
                Once I Saw a Little Bird
                Merry-Go-Round
                Circle
                If I Were an Apple
                Our Tree
                A Kite
                Clouds
                """
            )
        ),
        AgeGroup(
            "Class 2", "7–8",
            stories = titles(
                """
                Haldi's Adventure
                The Wind and the Sun
                Storm in the Garden
                Funny Bunny
                Curlylocks and the Three Bears
                The Mumbai Musicians
                The Magic Porridge Pot
                The Honest Woodcutter
                The Clever Farmer
                The Golden Goose
                """
            ),
            poems = titles(
                """
                First Day at School
                I Am Lucky!
                I Want
                A Smile
                Rain
                Zoo Manners
                Mr. Nobody
                On My Blackboard I Can Draw
                I Am the Music Man
                Granny Granny Please Comb My Hair
                """
            )
        ),
        AgeGroup(
            "Class 3", "8–9",
            stories = titles(
                """
                The Magic Garden
                Nina and the Baby Sparrows
                The Enormous Turnip
                A Little Fish Story
                The Yellow Butterfly
                The Story of the Road
                Little Tiger, Big Tiger
                The Magic Porridge Pot
                The Clever Farmer
                The Lion and the Clever Rabbit
                """
            ),
            poems = titles(
                """
                Good Morning
                Bird Talk
                Little by Little
                Sea Song
                The Balloon Man
                Trains
                Puppy and I
                What's in the Mailbox?
                Don't Tell
                He Is My Brother
                """
            )
        ),
        AgeGroup(
            "Class 4", "9–10",
            stories = titles(
                """
                The Little Fir Tree
                Nasruddin's Aim
                Alice in Wonderland
                The Scholar's Mother Tongue
                The Tinkling Temple
                The Donkey
                A Strange Wrestling Match
                Pinocchio
                The Giving Tree
                The Honest Woodcutter
                """
            ),
            poems = titles(
                """
                Wake Up!
                Noses
                Run!
                Why?
                Don't Be Afraid of the Dark
                Hiawatha
                A Watering Rhyme
                Books
                The Naughty Boy
                The Donkey
                """
            )
        ),
        AgeGroup(
            "Class 5", "10–11",
            stories = titles(
                """
                Wonderful Waste!
                Flying Together
                Robinson Crusoe
                My Elder Brother
                Rip Van Winkle
                The Talkative Barber
                The Magic Kite
                The Little Bully
                The Village Child and the City Child
                The Clever Birbal
                """
            ),
            poems = titles(
                """
                Ice-cream Man
                Teamwork
                My Shadow
                Crying
                Class Discussion
                Topsy-Turvy Land
                Nobody's Friend
                Song of People
                Malu Bhalu
                The Rainbow
                """
            )
        )
        */
    )
}
