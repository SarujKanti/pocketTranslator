package com.skd.dictionary.utils

import androidx.annotation.DrawableRes
import com.skd.dictionary.R

/**
 * The words of the Words screen, each with its picture: ten for a letter, listed in class order.
 * The first line of a letter is Nursery's two words, the next LKG's three and the last UKG's five.
 */
object WordPictures {

    private val letters: Map<Char, List<Pair<String, Int>>> = mapOf(
        'A' to listOf(
            "Apple" to R.drawable.word_apple, "Aeroplane" to R.drawable.word_aeroplane,
            "Ant" to R.drawable.word_ant, "Ambulance" to R.drawable.word_ambulance, "Anchor" to R.drawable.word_anchor,
            "Astronaut" to R.drawable.word_astronaut, "Alligator" to R.drawable.word_alligator, "Avocado" to R.drawable.word_avocado, "Axe" to R.drawable.word_axe, "Arrow" to R.drawable.word_arrow
        ),
        'B' to listOf(
            "Ball" to R.drawable.word_ball, "Banana" to R.drawable.word_banana,
            "Bear" to R.drawable.word_bear, "Bird" to R.drawable.word_bird, "Boat" to R.drawable.word_boat,
            "Book" to R.drawable.word_book, "Bus" to R.drawable.word_bus, "Butterfly" to R.drawable.word_butterfly, "Bell" to R.drawable.word_bell, "Bicycle" to R.drawable.word_bicycle
        ),
        'C' to listOf(
            "Cat" to R.drawable.word_cat, "Car" to R.drawable.word_car,
            "Cake" to R.drawable.word_cake, "Cow" to R.drawable.word_cow, "Crab" to R.drawable.word_crab,
            "Camel" to R.drawable.word_camel, "Carrot" to R.drawable.word_carrot, "Cup" to R.drawable.word_cup, "Clock" to R.drawable.word_clock, "Crown" to R.drawable.word_crown
        ),
        'D' to listOf(
            "Drum" to R.drawable.word_drum, "Dog" to R.drawable.word_dog,
            "Duck" to R.drawable.word_duck, "Deer" to R.drawable.word_deer, "Dolphin" to R.drawable.word_dolphin,
            "Dinosaur" to R.drawable.word_dinosaur, "Doll" to R.drawable.word_doll, "Door" to R.drawable.word_door, "Diamond" to R.drawable.word_diamond, "Dragon fruit" to R.drawable.word_dragon_fruit
        ),
        'E' to listOf(
            "Elephant" to R.drawable.word_elephant, "Egg" to R.drawable.word_egg,
            "Eagle" to R.drawable.word_eagle, "Ear" to R.drawable.word_ear, "Eye" to R.drawable.word_eye,
            "Earth" to R.drawable.word_earth, "Engine" to R.drawable.word_engine, "Envelope" to R.drawable.word_envelope, "Eraser" to R.drawable.word_eraser, "Eggplant" to R.drawable.word_eggplant
        ),
        'F' to listOf(
            "Fish" to R.drawable.word_fish, "Flower" to R.drawable.word_flower,
            "Frog" to R.drawable.word_frog, "Fox" to R.drawable.word_fox, "Fan" to R.drawable.word_fan,
            "Flag" to R.drawable.word_flag, "Fork" to R.drawable.word_fork, "Feather" to R.drawable.word_feather, "Football" to R.drawable.word_football, "Fire engine" to R.drawable.word_fire_engine
        ),
        'G' to listOf(
            "Grapes" to R.drawable.word_grapes, "Giraffe" to R.drawable.word_giraffe,
            "Goat" to R.drawable.word_goat, "Guitar" to R.drawable.word_guitar, "Gift" to R.drawable.word_gift,
            "Gorilla" to R.drawable.word_gorilla, "Goose" to R.drawable.word_goose, "Grasshopper" to R.drawable.word_grasshopper, "Glove" to R.drawable.word_glove, "Glasses" to R.drawable.word_glasses
        ),
        'H' to listOf(
            "House" to R.drawable.word_house, "Horse" to R.drawable.word_horse,
            "Hat" to R.drawable.word_hat, "Heart" to R.drawable.word_heart, "Hen" to R.drawable.word_hen,
            "Hippo" to R.drawable.word_hippo, "Honey" to R.drawable.word_honey, "Hammer" to R.drawable.word_hammer, "Helicopter" to R.drawable.word_helicopter, "Harmonica" to R.drawable.word_harmonica
        ),
        'I' to listOf(
            "Ice cream" to R.drawable.word_ice_cream, "Igloo" to R.drawable.word_igloo,
            "Island" to R.drawable.word_island, "Insect" to R.drawable.word_insect, "Iguana" to R.drawable.word_iguana,
            "Ice cube" to R.drawable.word_ice_cube, "Iron" to R.drawable.word_iron, "Ink bottle" to R.drawable.word_ink_bottle, "Icicle" to R.drawable.word_icicle, "Ivy" to R.drawable.word_ivy
        ),
        'J' to listOf(
            "Jug" to R.drawable.word_jug, "Jeep" to R.drawable.word_jeep,
            "Jar" to R.drawable.word_jar, "Jacket" to R.drawable.word_jacket, "Jeans" to R.drawable.word_jeans,
            "Jelly" to R.drawable.word_jelly, "Jellyfish" to R.drawable.word_jellyfish, "Jaguar" to R.drawable.word_jaguar, "Jackfruit" to R.drawable.word_jackfruit, "Joystick" to R.drawable.word_joystick
        ),
        'K' to listOf(
            "Kite" to R.drawable.word_kite, "Key" to R.drawable.word_key,
            "Kangaroo" to R.drawable.word_kangaroo, "Koala" to R.drawable.word_koala, "Kettle" to R.drawable.word_kettle,
            "Kiwi" to R.drawable.word_kiwi, "Kayak" to R.drawable.word_kayak, "Keyboard" to R.drawable.word_keyboard, "Kingfisher" to R.drawable.word_kingfisher, "Kiwi bird" to R.drawable.word_kiwi_bird
        ),
        'L' to listOf(
            "Lion" to R.drawable.word_lion, "Lemon" to R.drawable.word_lemon,
            "Leaf" to R.drawable.word_leaf, "Lamp" to R.drawable.word_lamp, "Lollipop" to R.drawable.word_lollipop,
            "Ladder" to R.drawable.word_ladder, "Ladybird" to R.drawable.word_ladybird, "Lobster" to R.drawable.word_lobster, "Lotus" to R.drawable.word_lotus, "Lighthouse" to R.drawable.word_lighthouse
        ),
        'M' to listOf(
            "Mango" to R.drawable.word_mango, "Monkey" to R.drawable.word_monkey,
            "Moon" to R.drawable.word_moon, "Mouse" to R.drawable.word_mouse, "Milk" to R.drawable.word_milk,
            "Mushroom" to R.drawable.word_mushroom, "Mirror" to R.drawable.word_mirror, "Motorbike" to R.drawable.word_motorbike, "Microphone" to R.drawable.word_microphone, "Mitten" to R.drawable.word_mitten
        ),
        'N' to listOf(
            "Nest" to R.drawable.word_nest, "Nose" to R.drawable.word_nose,
            "Nut" to R.drawable.word_nut, "Net" to R.drawable.word_net, "Nail" to R.drawable.word_nail,
            "Needle" to R.drawable.word_needle, "Notebook" to R.drawable.word_notebook, "Necklace" to R.drawable.word_necklace, "Nectarine" to R.drawable.word_nectarine, "Narwhal" to R.drawable.word_narwhal
        ),
        'O' to listOf(
            "Orange" to R.drawable.word_orange, "Owl" to R.drawable.word_owl,
            "Octopus" to R.drawable.word_octopus, "Onion" to R.drawable.word_onion, "Oven" to R.drawable.word_oven,
            "Otter" to R.drawable.word_otter, "Olive" to R.drawable.word_olive, "Ostrich" to R.drawable.word_ostrich, "Oar" to R.drawable.word_oar, "Orchid" to R.drawable.word_orchid
        ),
        'P' to listOf(
            "Parrot" to R.drawable.word_parrot, "Pizza" to R.drawable.word_pizza,
            "Panda" to R.drawable.word_panda, "Penguin" to R.drawable.word_penguin, "Pencil" to R.drawable.word_pencil,
            "Pear" to R.drawable.word_pear, "Pineapple" to R.drawable.word_pineapple, "Pumpkin" to R.drawable.word_pumpkin, "Peacock" to R.drawable.word_peacock, "Piano" to R.drawable.word_piano
        ),
        'Q' to listOf(
            "Queen" to R.drawable.word_queen, "Quilt" to R.drawable.word_quilt,
            "Quill" to R.drawable.word_quill, "Quail" to R.drawable.word_quail, "Question mark" to R.drawable.word_question_mark,
            "Quarter coin" to R.drawable.word_quarter_coin, "Quince" to R.drawable.word_quince, "Quartz" to R.drawable.word_quartz, "Quad bike" to R.drawable.word_quad_bike, "Quokka" to R.drawable.word_quokka
        ),
        'R' to listOf(
            "Rabbit" to R.drawable.word_rabbit, "Rainbow" to R.drawable.word_rainbow,
            "Rocket" to R.drawable.word_rocket, "Robot" to R.drawable.word_robot, "Ring" to R.drawable.word_ring,
            "Rose" to R.drawable.word_rose, "Ruler" to R.drawable.word_ruler, "Rooster" to R.drawable.word_rooster, "Raincoat" to R.drawable.word_raincoat, "Rhino" to R.drawable.word_rhino
        ),
        'S' to listOf(
            "Sun" to R.drawable.word_sun, "Shoe" to R.drawable.word_shoe,
            "Snake" to R.drawable.word_snake, "Spoon" to R.drawable.word_spoon, "Strawberry" to R.drawable.word_strawberry,
            "Scissors" to R.drawable.word_scissors, "Sunflower" to R.drawable.word_sunflower, "Starfish" to R.drawable.word_starfish, "Scooter" to R.drawable.word_scooter, "Submarine" to R.drawable.word_submarine
        ),
        'T' to listOf(
            "Tiger" to R.drawable.word_tiger, "Train" to R.drawable.word_train,
            "Tree" to R.drawable.word_tree, "Tomato" to R.drawable.word_tomato, "Turtle" to R.drawable.word_turtle,
            "Table" to R.drawable.word_table, "Tent" to R.drawable.word_tent, "Tractor" to R.drawable.word_tractor, "Teapot" to R.drawable.word_teapot, "Trumpet" to R.drawable.word_trumpet
        ),
        'U' to listOf(
            "Umbrella" to R.drawable.word_umbrella, "Unicorn" to R.drawable.word_unicorn,
            "Uniform" to R.drawable.word_uniform, "Urn" to R.drawable.word_urn, "Ukulele" to R.drawable.word_ukulele,
            "Unicycle" to R.drawable.word_unicycle, "USB stick" to R.drawable.word_usb_stick, "Utility truck" to R.drawable.word_utility_truck, "U-shaped magnet" to R.drawable.word_u_shaped_magnet, "Underground train" to R.drawable.word_underground_train
        ),
        'V' to listOf(
            "Van" to R.drawable.word_van, "Violin" to R.drawable.word_violin,
            "Vase" to R.drawable.word_vase, "Vest" to R.drawable.word_vest, "Volcano" to R.drawable.word_volcano,
            "Volleyball" to R.drawable.word_volleyball, "Vegetable" to R.drawable.word_vegetable, "Violet" to R.drawable.word_violet, "Vulture" to R.drawable.word_vulture, "Vacuum cleaner" to R.drawable.word_vacuum_cleaner
        ),
        'W' to listOf(
            "Watch" to R.drawable.word_watch, "Whale" to R.drawable.word_whale,
            "Watermelon" to R.drawable.word_watermelon, "Wheel" to R.drawable.word_wheel, "Window" to R.drawable.word_window,
            "Wolf" to R.drawable.word_wolf, "Worm" to R.drawable.word_worm, "Wagon" to R.drawable.word_wagon, "Windmill" to R.drawable.word_windmill, "Watering can" to R.drawable.word_watering_can
        ),
        'X' to listOf(
            "Xylophone" to R.drawable.word_xylophone, "X-ray" to R.drawable.word_x_ray,
            "X-ray fish" to R.drawable.word_x_ray_fish, "Xerus" to R.drawable.word_xerus, "X-shaped block" to R.drawable.word_x_shaped_block,
            "X-ray machine" to R.drawable.word_x_ray_machine, "Xylophone mallet" to R.drawable.word_xylophone_mallet, "Xolo dog" to R.drawable.word_xolo_dog, "Xenops" to R.drawable.word_xenops, "Xenopus" to R.drawable.word_xenopus
        ),
        'Y' to listOf(
            "Yo-yo" to R.drawable.word_yo_yo, "Yacht" to R.drawable.word_yacht,
            "Yak" to R.drawable.word_yak, "Yarn" to R.drawable.word_yarn, "Yam" to R.drawable.word_yam,
            "Yogurt" to R.drawable.word_yogurt, "Yeti" to R.drawable.word_yeti, "Yardstick" to R.drawable.word_yardstick, "Yellow pepper" to R.drawable.word_yellow_pepper, "Yellow tulip" to R.drawable.word_yellow_tulip
        ),
        'Z' to listOf(
            "Zebra" to R.drawable.word_zebra, "Zip" to R.drawable.word_zip,
            "Zoo gate" to R.drawable.word_zoo_gate, "Zebu" to R.drawable.word_zebu, "Zigzag" to R.drawable.word_zigzag,
            "Zinnia" to R.drawable.word_zinnia, "Zucchini" to R.drawable.word_zucchini, "Zither" to R.drawable.word_zither, "Zeppelin" to R.drawable.word_zeppelin, "Zinc ingot" to R.drawable.word_zinc_ingot
        )
    )

    private val pictures: Map<String, Int> = letters.values.flatten().toMap()

    /** Words the speech engine would read wrongly, with how to say them. */
    private val respelt = mapOf("Yo-yo" to "yo yo")

    fun wordsOf(letter: Char): List<Example> =
        letters[letter].orEmpty().map { (word, _) -> Example(word, "", respelt[word] ?: word) }

    @DrawableRes
    fun of(word: String): Int? = pictures[word]
}
