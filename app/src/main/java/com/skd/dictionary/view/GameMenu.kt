package com.skd.dictionary.view

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import com.skd.dictionary.R
import java.util.concurrent.Executors

/**
 * The menu of games, for Maths and Word games alike: a grid of big cards in the look of the Home
 * screen's subject cards. Two cards go across a phone and three or four across a tablet. When one
 * card would be left over, the first one is made wide, so every row is full.
 */
object GameMenu {

    /**
     * One card: the [title] of a game, what stands for it (a drawing, [picture], or a short [sign]
     * such as "+"), and the [stars] won in it, or a [note] for a screen that only teaches.
     */
    class Item(
        val title: String,
        @DrawableRes val picture: Int = 0,
        val sign: String = "",
        val stars: Int = 0,
        val note: String? = null,
        val open: (View) -> Unit,
    )

    private val COLOURS = listOf(
        R.color.home_maths_from to R.color.home_maths_to,
        R.color.home_stories_from to R.color.home_stories_to,
        R.color.home_rhymes_from to R.color.home_rhymes_to,
        R.color.home_play_from to R.color.home_play_to,
        R.color.home_colouring_from to R.color.home_colouring_to,
        R.color.home_quiz_from to R.color.home_quiz_to,
        R.color.home_english_from to R.color.home_english_to,
        R.color.home_words_from to R.color.home_words_to,
    )

    /** The drawings already painted, by drawing and size. */
    private val pictures = LruCache<Long, Bitmap>(32)
    private val painter = Executors.newSingleThreadExecutor()
    private val screen = Handler(Looper.getMainLooper())

    /**
     * The app's drawings are detailed, so each is painted once, away from the screen's own thread,
     * and put on its card when ready: a menu opens without waiting for its pictures.
     */
    private fun show(view: ImageView, @DrawableRes drawing: Int, side: Int) {
        val key = (drawing.toLong() shl 32) or side.toLong()
        pictures.get(key)?.let {
            view.setImageBitmap(it)
            return
        }
        val context = view.context.applicationContext
        painter.execute {
            val vector = ContextCompat.getDrawable(context, drawing) ?: return@execute
            val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            vector.setBounds(0, 0, side, side)
            vector.draw(Canvas(bitmap))
            pictures.put(key, bitmap)
            screen.post { view.setImageBitmap(bitmap) }
        }
    }

    /** How many cards go side by side in [widthDp] of room. */
    fun columns(widthDp: Int) = when {
        widthDp < 560 -> 2
        widthDp < 900 -> 3
        else -> 4
    }

    /** Fills [box] with [items]; [sidesDp] is the room the screen keeps clear at each side. */
    fun fill(box: LinearLayout, items: List<Item>, sidesDp: Int) {
        box.removeAllViews()
        val context = box.context
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val columns = columns(context.resources.configuration.screenWidthDp - 2 * sidesDp)
        val wideFirst = items.size > 1 && items.size % columns == 1
        val rows = if (wideFirst) listOf(items.take(1)) + items.drop(1).chunked(columns) else items.chunked(columns)
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val inflater = LayoutInflater.from(context)
        var n = 0
        rows.forEachIndexed { r, line ->
            val row = LinearLayout(context).apply { isBaselineAligned = false }
            box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            // A short last row sits in the middle, its cards the same size as the others
            val spare = if (wideFirst && r == 0) 0 else columns - line.size
            fun gap() {
                if (spare > 0) row.addView(View(context), LinearLayout.LayoutParams(0, 1, spare / 2f))
            }
            gap()
            line.forEach { item ->
                val (fromId, toId) = COLOURS[n % COLOURS.size]
                val from = ContextCompat.getColor(context, fromId)
                val to = ContextCompat.getColor(context, toId)
                val card = inflater.inflate(R.layout.item_game_card, row, false)
                fun rounded(color: Int) = GradientDrawable().apply {
                    setColor(color)
                    cornerRadius = dp(24).toFloat()
                }
                // The white panel of the name, standing on a lip of the card's colour
                card.background = LayerDrawable(arrayOf(rounded(to), rounded(ContextCompat.getColor(context, R.color.surface))))
                    .apply { setLayerInset(1, 0, 0, 0, dp(5)) }
                card.clipToOutline = true
                card.findViewById<View>(R.id.gameTop).background =
                    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(from, to))
                card.findViewById<ImageView>(R.id.ivGame).apply {
                    isVisible = item.picture != 0
                    if (item.picture != 0) {
                        show(this, item.picture, context.resources.getDimensionPixelSize(R.dimen.game_art_circle) - dp(24))
                    }
                }
                card.findViewById<TextView>(R.id.tvGameSign).apply {
                    isVisible = item.picture == 0
                    text = item.sign
                    setTextColor(to)
                }
                card.findViewById<TextView>(R.id.tvGameName).apply {
                    text = item.title
                    setTextColor(if (night) ColorUtils.blendARGB(from, Color.WHITE, 0.45f) else to)
                }
                card.findViewById<TextView>(R.id.tvGameStars).apply {
                    text = item.note ?: ("★".repeat(item.stars) + "☆".repeat((3 - item.stars).coerceAtLeast(0)))
                    val starSize = context.resources.getDimension(R.dimen.game_star_text)
                    setTextSize(TypedValue.COMPLEX_UNIT_PX, if (item.note != null) starSize * 0.8f else starSize)
                    setTextColor(
                        ContextCompat.getColor(
                            context,
                            when {
                                item.note != null -> R.color.text_secondary
                                item.stars > 0 -> R.color.home_play_from
                                else -> R.color.text_secondary
                            },
                        )
                    )
                }
                card.contentDescription = item.title
                card.setOnClickListener { item.open(it) }
                row.addView(card)
                card.alpha = 0f
                card.translationY = dp(18).toFloat()
                card.animate().alpha(1f).translationY(0f).setStartDelay(45L * n).setDuration(220).start()
                n++
            }
            gap()
        }
    }
}
