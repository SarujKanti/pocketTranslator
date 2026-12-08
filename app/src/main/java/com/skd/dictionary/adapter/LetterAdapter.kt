package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R

/** Horizontal A–Z picker with one highlighted letter. */
class LetterAdapter(
    private val onLetterClick: (Int) -> Unit
) : RecyclerView.Adapter<LetterAdapter.LetterViewHolder>() {

    private var letters: List<Char> = emptyList()
    private var selected = 0

    fun submit(newLetters: List<Char>, selectedPosition: Int) {
        val previous = selected
        selected = selectedPosition
        if (letters != newLetters) {
            letters = newLetters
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
        holder.label.text = letters[position].toString()
        holder.label.isSelected = position == selected
        holder.label.setOnClickListener { onLetterClick(holder.bindingAdapterPosition) }
    }

    override fun getItemCount() = letters.size
}
