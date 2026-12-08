package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.utils.Letter
import java.util.Locale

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
        holder.label.showLetter(letters[position], locale)
        holder.label.isSelected = position == selected
        holder.label.setOnClickListener { onLetterClick(holder.bindingAdapterPosition) }
    }

    override fun getItemCount() = letters.size
}
