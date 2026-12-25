package com.skd.dictionary.utils

import android.content.Context
import android.graphics.Typeface
import com.skd.dictionary.constant.StringConstant
import java.util.Locale
import kotlin.math.hypot

/**
 * Hand-made tracing lines for Hindi, Marathi, Telugu and Bengali, in the order and direction
 * children are taught to write each letter at school (Hindi and Marathi: body, stems top to bottom,
 * then the line along the top; Bengali: the matra first where the letter has a full one, then stems
 * and body, as in the writing videos it was drawn from; Telugu: body first, the small head tick last).
 *
 * Each letter's lines are kept in assets/tracing/<code>.txt as points in percent of the letter's
 * ink box in the bundled Noto font, so they sit on the letter the child sees. Marathi is written in
 * the same script as Hindi: the letters it writes its own way (ल and श) or only it has (ळ, ऑ, ॲ)
 * are in mr.txt and drawn in their Marathi form, and every other letter uses the Hindi lines.
 */
object ScriptStrokes {

    /** How wide the font's own lines are, as a share of the text size. */
    const val THICKNESS_SHARE = 0.113f

    private class Script(
        val code: String,
        val font: String,
        /** The language the letters are shaped for, which picks Marathi's own ल and श. */
        val locale: Locale? = null,
        /** Where a letter's lines are found when this script's own file has none. */
        val shared: String? = null
    )

    private val scripts = mapOf(
        StringConstant.HINDI to Script("hi", "fonts/NotoSansDevanagari-Bold.ttf"),
        StringConstant.MARATHI to Script(
            "mr", "fonts/NotoSansDevanagari-Bold.ttf", Locale(StringConstant.SHORT_MARATHI, StringConstant.INDIA), shared = "hi"
        ),
        StringConstant.TELUGU to Script("te", "fonts/NotoSansTelugu-Bold.ttf"),
        StringConstant.BENGALI to Script("bn", "fonts/NotoSansBengali-Bold.ttf")
    )

    private val typefaces = HashMap<String, Typeface?>()
    private val letters = HashMap<String, Map<String, List<Stroke>>>()

    fun covers(alphabetName: String): Boolean = scripts.containsKey(alphabetName)

    /** The language to shape the letter in, or null for the font's own forms. */
    fun locale(alphabetName: String): Locale? = scripts[alphabetName]?.locale

    fun typeface(context: Context, alphabetName: String): Typeface? {
        val script = scripts[alphabetName] ?: return null
        return typefaces.getOrPut(script.font) {
            try {
                Typeface.createFromAsset(context.assets, script.font)
            } catch (e: RuntimeException) {
                null
            }
        }
    }

    /** The letter's lines in percent of its ink box, or null when none are known. */
    fun of(context: Context, alphabetName: String, letter: String): List<Stroke>? {
        val script = scripts[alphabetName] ?: return null
        // A mark that never stands alone is shown on a non-breaking space; its lines are kept without it.
        val key = key(letter)
        return table(context, script.code)[key] ?: script.shared?.let { table(context, it)[key] }
    }

    /** The letter as its lines are filed: without the space a lone mark is shown on. */
    fun key(letter: String): String = letter.trim { it == '\u00A0' || it.isWhitespace() }

    private fun table(context: Context, code: String) = letters.getOrPut(code) { load(context, code) }

    private fun load(context: Context, code: String): Map<String, List<Stroke>> = try {
        context.assets.open("tracing/$code.txt").bufferedReader(Charsets.UTF_8).useLines { parse(it) }
    } catch (e: java.io.IOException) {
        emptyMap()
    }

    internal fun parse(lines: Sequence<String>): Map<String, List<Stroke>> {
        val out = HashMap<String, List<Stroke>>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val cut = line.indexOf('=')
            if (cut <= 0) continue
            val strokes = line.substring(cut + 1).split('|').mapNotNull { part ->
                val points = part.trim().split(' ').mapNotNull { pair ->
                    val xy = pair.split(',')
                    val x = xy.getOrNull(0)?.toFloatOrNull()
                    val y = xy.getOrNull(1)?.toFloatOrNull()
                    if (x == null || y == null) null else Pt(x, y)
                }
                points.takeIf { it.size >= 2 }
            }
            if (strokes.isNotEmpty()) out[line.substring(0, cut)] = strokes
        }
        return out
    }

    /** Points [step] board units apart along the line, lightly rounded, as the toy follows them. */
    fun spaced(points: List<Pt>, step: Float = STEP): Stroke {
        val out = ArrayList<Pt>()
        out += points.first()
        var carried = 0f
        for (i in 1 until points.size) {
            var from = points[i - 1]
            val to = points[i]
            var segment = hypot(to.x - from.x, to.y - from.y)
            while (segment > 0f && carried + segment >= step) {
                val t = (step - carried) / segment
                val p = Pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
                out += p
                from = p
                segment = hypot(to.x - from.x, to.y - from.y)
                carried = 0f
            }
            carried += segment
        }
        val last = points.last()
        if (hypot(last.x - out.last().x, last.y - out.last().y) > 1f) out += last
        if (out.size < 2) out += Pt(last.x + 1f, last.y)
        if (out.size < 4) return out
        return out.mapIndexed { i, p ->
            if (i == 0 || i == out.lastIndex) p
            else Pt((out[i - 1].x + 2 * p.x + out[i + 1].x) / 4f, (out[i - 1].y + 2 * p.y + out[i + 1].y) / 4f)
        }
    }

    private const val STEP = 8f
}
