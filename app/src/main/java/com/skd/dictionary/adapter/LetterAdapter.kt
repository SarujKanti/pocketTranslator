package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.utils.Letter
import java.util.Locale
import kotlin.math.roundToInt

/** Puts a letter on a chip. [locale] picks the right shapes where languages share a script. */
fun TextView.showLetter(letter: Letter, locale: Locale) {
    textLocale = locale
    text = letter.glyph
    // Chandrabindu is drawn wholly above the line, so push it down to the chip's middle.
    val drop = if (letter.glyph.endsWith('ঁ')) textSize.toInt() else 0
    setPadding(paddingLeft, drop, paddingRight, 0)
}

/** Horizontal letter picker for phones, with one highlighted letter. */
class LetterAdapter(
    private val onLetterClick: (Int) -> Unit
) : RecyclerView.Adapter<LetterAdapter.LetterViewHolder>() {

    private var letters: List<Letter> = emptyList()
    private var locale: Locale = Locale.US
    private var selected = 0
    private var chipWidth = 0

    /** Widens the chips a little so a whole number of them fills a row [rowWidth] pixels wide. */
    fun fitInto(rowWidth: Int, density: Float) {
        val fitting = (rowWidth / (SLOT_DP * density)).toInt()
        // Rounded per side, as the item layout's margins are.
        val gap = 2 * (GAP_DP / 2f * density).roundToInt()
        val width = if (fitting > 0) rowWidth / fitting - gap else 0
        if (width != chipWidth) {
            chipWidth = width
            notifyDataSetChanged()
        }
    }

    /** @param newLocale picks the right letter shapes where languages share a script. */
    fun submit(newLetters: List<Letter>, selectedPosition: Int, newLocale: Locale) {
        val previous = selected
        selected = selectedPosition
        if (letters != newLetters || locale != newLocale) {
            letters = newLetters
            locale = newLocale
            notifyDataSetChanged()
        } else {
            // Rebind only the two chips that changed, so the row keeps its scroll position.
            notifyItemChanged(previous)
            notifyItemChanged(selected)
        }
    }

    class LetterViewHolder(val label: TextView) : RecyclerView.ViewHolder(label)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LetterViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_letter, parent, false) as TextView
        return LetterViewHolder(view)
    }

    override fun onBindViewHolder(holder: LetterViewHolder, position: Int) {
        if (chipWidth > 0) holder.label.minWidth = chipWidth
        holder.label.showLetter(letters[position], locale)
        holder.label.isSelected = position == selected
        holder.label.setOnClickListener { onLetterClick(holder.bindingAdapterPosition) }
    }

    override fun getItemCount() = letters.size

    private companion object {
        /** The space between two chips, and the least room a chip takes including it. */
        const val GAP_DP = 6
        const val SLOT_DP = 46
    }
}
