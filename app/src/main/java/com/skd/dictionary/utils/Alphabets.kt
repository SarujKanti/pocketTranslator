package com.skd.dictionary.utils

import androidx.annotation.StringRes
import com.skd.dictionary.R
import com.skd.dictionary.constant.StringConstant
import java.util.Locale

/**
 * One letter on the Learn tab.
 *
 * @param glyph what is drawn on the board
 * @param reading how it sounds, in English letters
 * @param spoken what the speech engine says, when the glyph alone would not do
 * @param examples words that start with the letter, shown once it has been played
 */
data class Letter(
    val glyph: String,
    val reading: String,
    val spoken: String = glyph,
    val examples: List<Example> = emptyList()
)

/** A word that starts with a letter, with a picture (an emoji) to show it. [spoken] is how the speech engine should say it, when the spelling would be read wrongly. */
data class Example(val word: String, val emoji: String, val spoken: String = word)

/** A set of letters picked with one side of the switch, e.g. vowels. */
data class LetterGroup(@StringRes val label: Int, val letters: List<Letter>)

/**
 * @param nativeName the language's name in its own script
 * @param locales voices to try, best first
 * @param topSample a letter whose height gives the upper guide line
 * @param midSample a letter whose height gives the dashed middle line, if the script has one
 * @param fitEachLetter true when each letter is sized to fill the board by itself, for scripts
 *   whose wide letters would otherwise all be drawn small
 * @param groupsMatch true when the groups hold the same letters in the same order (ABC and abc)
 * @param kidsComingSoon true when the kids section (Play) is not ready for the language yet: it is
 *   listed there as coming soon and cannot be picked. Tracing and writing work for every language
 */
data class Alphabet(
    val name: String,
    val nativeName: String,
    val locales: List<Locale>,
    val groups: List<LetterGroup>,
    val topSample: String,
    val midSample: String? = null,
    val fitEachLetter: Boolean = false,
    val groupsMatch: Boolean = false,
    val isRightToLeft: Boolean = false,
    val kidsComingSoon: Boolean = false,
    /** The script hangs its letters from a line along the top (Devanagari and Bengali), drawn last. */
    val headline: Boolean = false,
    /** How each letter is really written, as the pen moves, if that is known. */
    val order: ((String) -> List<Stroke>?)? = null,
    /** How a letter and its word are said together: %1\$s is the letter, %2\$s the word. */
    val saying: String = "%1\$s for %2\$s"
) {
    /** The groups of letters only, without the numbers that English adds after ABC and abc. */
    val letterGroups: List<LetterGroup> get() = groups.filter { it.label != R.string.group_numbers }

    /** The letter and a word said together; a Tamil consonant is said without its dot. */
    fun said(letter: String, word: String): String =
        saying.format(letter.removeSuffix("\u0BCD"), word)

    /**
     * What is said once a letter is played, in order: the letter on its own, then each of its words
     * with it ("A", "A for Apple", "A for Aeroplane"). With [only], just that one word with the letter.
     */
    fun sayings(letter: Letter, only: Example? = null): List<String> =
        if (only != null) listOf(said(letter.spoken, only.spoken))
        else listOf(letter.spoken) + letter.examples.map { said(letter.spoken, it.spoken) }
}

/** English and the eight Indian languages the app translates to. */
object Alphabets {

    /** Parses "glyph reading, glyph reading, …". A reading may itself contain spaces. */
    private fun letters(list: String): List<Letter> = list.split(",").map {
        val entry = it.trim()
        Letter(entry.substringBefore(' '), entry.substringAfter(' ').trim())
    }

    /** Gives each letter the example words listed for it, if any. */
    private fun List<Letter>.withExamples(words: Map<String, List<Example>>) =
        map { letter -> words[letter.glyph.uppercase()]?.let { letter.copy(examples = it) } ?: letter }

    private fun vowels(list: List<Letter>) = LetterGroup(R.string.group_vowels, list)

    private fun consonants(list: List<Letter>) = LetterGroup(R.string.group_consonants, list)

    /** 1 to 10, each with its name and that many things to count ("3 for three apples"). */
    private fun numbers(): List<Letter> {
        val names = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten")
        val things = listOf(
            "sun" to "☀️", "ducks" to "🦆", "apples" to "🍎", "fish" to "🐟", "balls" to "⚽",
            "stars" to "⭐", "balloons" to "🎈", "flowers" to "🌸", "butterflies" to "🦋", "cars" to "🚗",
        )
        return names.mapIndexed { i, name ->
            val n = i + 1
            val (thing, emoji) = things[i]
            // Five to a line, so ten fit their card
            val picture = (1..n).joinToString("") { k -> if (k == 6) "\n$emoji" else emoji }
            Letter("$n", name, name, listOf(Example("$name $thing", picture)))
        }
    }

    private fun indian(code: String) = listOf(Locale(code, StringConstant.INDIA))

    private val english = Alphabet(
        name = "English",
        nativeName = "ABC",
        locales = listOf(Locale.US),
        groups = listOf(
            LetterGroup(
                R.string.case_upper,
                ('A'..'Z').map { Letter("$it", "$it", "$it") }.withExamples(ExampleWords.english)
            ),
            // Speaking the capital avoids the engine reading "a" as the article.
            LetterGroup(
                R.string.case_lower,
                ('a'..'z').map { Letter("$it", "$it", "${it.uppercaseChar()}") }
                    .withExamples(ExampleWords.english)
            ),
            // After ABC and abc: the numbers 1 to 10, traced the same way, each with things to count
            LetterGroup(R.string.group_numbers, numbers())
        ),
        topSample = "H",
        midSample = "x",
        groupsMatch = true
    )

    // Devanagari consonants shared by Hindi and Marathi, from ka to ha.
    private val devanagariConsonants = letters(
        """क ka, ख kha, ग ga, घ gha, ङ nga, च cha, छ chha, ज ja, झ jha, ञ nya,
        ट Ta, ठ Tha, ड Da, ढ Dha, ण Na, त ta, थ tha, द da, ध dha, न na,
        प pa, फ pha, ब ba, भ bha, म ma, य ya, र ra, ल la, व va, श sha, ष Sha, स sa, ह ha"""
    )

    private val devanagariVowels = letters(
        """अ a, आ aa, इ i, ई ee, उ u, ऊ oo, ऋ ri, ए e, ऐ ai, ओ o, औ au, अं an, अः ah"""
    )

    private val hindi = Alphabet(
        name = StringConstant.HINDI,
        kidsComingSoon = true,
        nativeName = "हिंदी",
        locales = indian(StringConstant.SHORT_HINDI),
        groups = listOf(
            vowels((devanagariVowels + letters("अँ an")).withExamples(ExampleWords.hindi)),
            consonants(
                (devanagariConsonants + letters("क्ष ksha, त्र tra, ज्ञ gya, श्र shra"))
                    .withExamples(ExampleWords.hindi)
            )
        ),
        topSample = "क",
        headline = true,
        order = DevanagariOrder::of,
        saying = "%1\$s से %2\$s"
    )

    private val tamil = Alphabet(
        name = StringConstant.TAMIL,
        kidsComingSoon = true,
        nativeName = "தமிழ்",
        locales = indian(StringConstant.SHORT_TAMIL),
        groups = listOf(
            vowels(
                letters(
                    """அ a, ஆ aa, இ i, ஈ ee, உ u, ஊ oo, எ e, ஏ ae, ஐ ai, ஒ o, ஓ oa, ஔ au,
                    ஃ akh"""
                ).withExamples(ExampleWords.tamil)
            ),
            consonants(
                letters(
                    """க் k, ங் ng, ச் ch, ஞ் nj, ட் t, ண் N, த் th, ந் n, ப் p, ம் m,
                    ய் y, ர் r, ல் l, வ் v, ழ் zh, ள் L, ற் R, ன் n, ஜ ja, ஷ sha, ஸ sa, ஹ ha"""
                ).withExamples(ExampleWords.tamil)
            )
        ),
        topSample = "க",
        fitEachLetter = true,
        saying = "%1\$s, %2\$s"
    )

    private val telugu = Alphabet(
        name = StringConstant.TELUGU,
        kidsComingSoon = true,
        nativeName = "తెలుగు",
        locales = indian(StringConstant.SHORT_TELUGU),
        groups = listOf(
            vowels(
                letters(
                    """అ a, ఆ aa, ఇ i, ఈ ee, ఉ u, ఊ oo, ఋ ru, ౠ roo, ఎ e, ఏ ae, ఐ ai,
                    ఒ o, ఓ oa, ఔ au, అం am, అః aha"""
                ).withExamples(ExampleWords.telugu)
            ),
            consonants(
                letters(
                    """క ka, ఖ kha, గ ga, ఘ gha, ఙ nga, చ cha, ఛ chha, జ ja, ఝ jha, ఞ nya,
                    ట Ta, ఠ Tha, డ Da, ఢ Dha, ణ Na, త ta, థ tha, ద da, ధ dha, న na,
                    ప pa, ఫ pha, బ ba, భ bha, మ ma, య ya, ర ra, ల la, వ va, శ sha,
                    ష Sha, స sa, హ ha, ళ La, క్ష ksha, ఱ Ra"""
                ).withExamples(ExampleWords.telugu)
            )
        ),
        topSample = "క",
        fitEachLetter = true,
        saying = "%1\$s, %2\$s"
    )

    private val kannada = Alphabet(
        name = StringConstant.KANNADA,
        kidsComingSoon = true,
        nativeName = "ಕನ್ನಡ",
        locales = indian(StringConstant.SHORT_KANNADA),
        groups = listOf(
            vowels(
                letters(
                    """ಅ a, ಆ aa, ಇ i, ಈ ee, ಉ u, ಊ oo, ಋ ru, ಎ e, ಏ ae, ಐ ai, ಒ o, ಓ oa,
                    ಔ au, ಅಂ am, ಅಃ aha"""
                ).withExamples(ExampleWords.kannada)
            ),
            consonants(
                letters(
                    """ಕ ka, ಖ kha, ಗ ga, ಘ gha, ಙ nga, ಚ cha, ಛ chha, ಜ ja, ಝ jha, ಞ nya,
                    ಟ Ta, ಠ Tha, ಡ Da, ಢ Dha, ಣ Na, ತ ta, ಥ tha, ದ da, ಧ dha, ನ na,
                    ಪ pa, ಫ pha, ಬ ba, ಭ bha, ಮ ma, ಯ ya, ರ ra, ಲ la, ವ va, ಶ sha,
                    ಷ Sha, ಸ sa, ಹ ha, ಳ La"""
                ).withExamples(ExampleWords.kannada)
            )
        ),
        topSample = "ಕ",
        fitEachLetter = true,
        saying = "%1\$s, %2\$s"
    )

    private val bengali = Alphabet(
        name = StringConstant.BENGALI,
        kidsComingSoon = true,
        nativeName = "বাংলা",
        locales = indian(StringConstant.SHORT_BENGALI),
        groups = listOf(
            vowels(
                letters(
                    """অ o, আ aa, ই i, ঈ ee, উ u, ঊ oo, ঋ ri, এ e, ঐ oi, ও o, ঔ ou"""
                ).withExamples(ExampleWords.bengali)
            ),
            consonants(
                letters(
                    """ক ko, খ kho, গ go, ঘ gho, ঙ ngo, চ cho, ছ chho, জ jo, ঝ jho, ঞ nyo,
                    ট To, ঠ Tho, ড Do, ঢ Dho, ণ No, ত to, থ tho, দ do, ধ dho, ন no,
                    প po, ফ pho, ব bo, ভ bho, ম mo, য jo, র ro, ল lo, শ sho, ষ sho,
                    স so, হ ho, ড় Ro, ঢ় Rho, য় yo, ৎ t"""
                ).withExamples(ExampleWords.bengali) + listOf(
                    // Marks that never stand alone sit on a non-breaking space,
                    // which stops a dotted circle being drawn under them.
                    Letter(" ং", "ng", "অনুস্বার"),
                    Letter(" ঃ", "h", "বিসর্গ"),
                    Letter(" ঁ", "n", "চন্দ্রবিন্দু")
                )
            )
        ),
        topSample = "ক",
        headline = true,
        saying = "%1\$s-তে %2\$s"
    )

    private val marathi = Alphabet(
        name = StringConstant.MARATHI,
        kidsComingSoon = true,
        nativeName = "मराठी",
        locales = indian(StringConstant.SHORT_MARATHI),
        groups = listOf(
            vowels((devanagariVowels + letters("ॲ a, ऑ aw")).withExamples(ExampleWords.marathi)),
            consonants(
                (devanagariConsonants + letters("ळ La, क्ष ksha, ज्ञ dnya"))
                    .withExamples(ExampleWords.marathi)
            )
        ),
        topSample = "क",
        headline = true,
        order = DevanagariOrder::of,
        saying = "%1\$s, %2\$s"
    )

    private val gujarati = Alphabet(
        name = StringConstant.GUJARATI,
        kidsComingSoon = true,
        nativeName = "ગુજરાતી",
        locales = indian(StringConstant.SHORT_GUJARATI),
        groups = listOf(
            vowels(
                letters(
                    """અ a, આ aa, ઇ i, ઈ ee, ઉ u, ઊ oo, ઋ ri, એ e, ઐ ai, ઓ o, ઔ au, અં an,
                    અઃ ah"""
                ).withExamples(ExampleWords.gujarati)
            ),
            consonants(
                letters(
                    """ક ka, ખ kha, ગ ga, ઘ gha, ચ cha, છ chha, જ ja, ઝ jha, ટ Ta, ઠ Tha,
                    ડ Da, ઢ Dha, ણ Na, ત ta, થ tha, દ da, ધ dha, ન na, પ pa, ફ pha,
                    બ ba, ભ bha, મ ma, ય ya, ર ra, લ la, વ va, શ sha, ષ Sha, સ sa,
                    હ ha, ળ La, ક્ષ ksha, જ્ઞ gya"""
                ).withExamples(ExampleWords.gujarati)
            )
        ),
        topSample = "ક",
        saying = "%1\$s થી %2\$s"
    )

    private val urdu = Alphabet(
        name = StringConstant.URDU,
        kidsComingSoon = true,
        nativeName = "اردو",
        locales = listOf(
            Locale(StringConstant.SHORT_URDU, StringConstant.INDIA),
            Locale(StringConstant.SHORT_URDU, "PK")
        ),
        // Urdu is taught as one list, and each letter is read out by its name.
        groups = listOf(
            LetterGroup(
                R.string.group_letters,
                listOf(
                    Letter("ا", "alif", "الف"),
                    Letter("ب", "be", "بے"),
                    Letter("پ", "pe", "پے"),
                    Letter("ت", "te", "تے"),
                    Letter("ٹ", "Te", "ٹے"),
                    Letter("ث", "se", "ثے"),
                    Letter("ج", "jeem", "جیم"),
                    Letter("چ", "che", "چے"),
                    Letter("ح", "baRi he", "بڑی حے"),
                    Letter("خ", "khe", "خے"),
                    Letter("د", "daal", "دال"),
                    Letter("ڈ", "Daal", "ڈال"),
                    Letter("ذ", "zaal", "ذال"),
                    Letter("ر", "re", "رے"),
                    Letter("ڑ", "Re", "ڑے"),
                    Letter("ز", "ze", "زے"),
                    Letter("ژ", "zhe", "ژے"),
                    Letter("س", "seen", "سین"),
                    Letter("ش", "sheen", "شین"),
                    Letter("ص", "suad", "صاد"),
                    Letter("ض", "zuad", "ضاد"),
                    Letter("ط", "toe", "طوئے"),
                    Letter("ظ", "zoe", "ظوئے"),
                    Letter("ع", "ain", "عین"),
                    Letter("غ", "ghain", "غین"),
                    Letter("ف", "fe", "فے"),
                    Letter("ق", "qaaf", "قاف"),
                    Letter("ک", "kaaf", "کاف"),
                    Letter("گ", "gaaf", "گاف"),
                    Letter("ل", "laam", "لام"),
                    Letter("م", "meem", "میم"),
                    Letter("ن", "noon", "نون"),
                    Letter("و", "wao", "واؤ"),
                    Letter("ہ", "choti he", "چھوٹی ہے"),
                    Letter("ھ", "do-chashmi he", "دو چشمی ہے"),
                    Letter("ء", "hamza", "ہمزہ"),
                    Letter("ی", "choti ye", "چھوٹی یے"),
                    Letter("ے", "baRi ye", "بڑی یے")
                ).withExamples(ExampleWords.urdu)
            )
        ),
        topSample = "ا",
        isRightToLeft = true,
        saying = "%1\$s سے %2\$s"
    )

    /** In the order of the language list: English first, then as on the Translate tab. */
    val all: List<Alphabet> =
        listOf(english, hindi, tamil, telugu, kannada, bengali, marathi, gujarati, urdu)
}
