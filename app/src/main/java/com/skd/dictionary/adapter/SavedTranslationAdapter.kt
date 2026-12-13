package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.utils.SavedTranslation

class SavedTranslationAdapter(
    private val onOpen: (SavedTranslation) -> Unit,
    private val onDelete: (SavedTranslation) -> Unit
) : RecyclerView.Adapter<SavedTranslationAdapter.ViewHolder>() {

    private var items: List<SavedTranslation> = emptyList()

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val languages: TextView = view.findViewById(R.id.tvSavedLanguages)
        val text: TextView = view.findViewById(R.id.tvSavedText)
        val translation: TextView = view.findViewById(R.id.tvSavedTranslation)
        val delete: View = view.findViewById(R.id.btnDeleteSaved)
    }

    fun submit(newItems: List<SavedTranslation>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = ViewHolder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_saved_translation, parent, false)
    )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.languages.text = holder.itemView.context
            .getString(R.string.language_pair, item.source, item.target)
        holder.text.text = item.text
        holder.translation.text = item.translation
        holder.itemView.setOnClickListener { onOpen(item) }
        holder.delete.setOnClickListener { onDelete(item) }
    }

    override fun getItemCount(): Int = items.size
}
