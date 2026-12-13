package com.skd.dictionary.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import com.skd.dictionary.R

class LanguageSpinnerAdapter(
    context: Context,
    private val items: List<LanguageItem>
) : ArrayAdapter<LanguageSpinnerAdapter.LanguageItem>(context, 0, items) {

    data class LanguageItem(
        val name: String,
        val flag: String,
        val nativeScript: String,
        /** False for a language that is listed but cannot be picked yet. */
        val enabled: Boolean = true
    )

    /** A language that is not ready yet is listed but cannot be picked. */
    override fun areAllItemsEnabled() = items.all { it.enabled }

    override fun isEnabled(position: Int) = items[position].enabled

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_spinner_selected, parent, false)
        val item = items[position]
        view.findViewById<TextView>(R.id.tvFlag).text = item.flag
        view.findViewById<TextView>(R.id.tvLanguageName).text = item.name
        return view
    }

    override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view = convertView ?: LayoutInflater.from(context)
            .inflate(R.layout.item_spinner_dropdown, parent, false)
        val item = items[position]
        view.findViewById<TextView>(R.id.tvFlag).text = item.flag
        view.findViewById<TextView>(R.id.tvLanguageName).text = item.name
        view.findViewById<TextView>(R.id.tvNativeScript).text = item.nativeScript
        // A disabled row is dimmed, with a tag on the right. Rows are reused, so both are always set.
        val dim = if (item.enabled) 1f else 0.45f
        view.findViewById<TextView>(R.id.tvLanguageName).alpha = dim
        view.findViewById<TextView>(R.id.tvNativeScript).alpha = dim
        view.findViewById<TextView>(R.id.tvComingSoon).visibility = if (item.enabled) View.GONE else View.VISIBLE
        return view
    }
}
