package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R

/** The story or poem titles of the Read tab. A title without text yet cannot be opened. */
class ReadTitleAdapter(private val onOpen: (String) -> Unit) :
    RecyclerView.Adapter<ReadTitleAdapter.Holder>() {

    data class Item(val title: String, val ready: Boolean)

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvTitleName)
        val soon: View = view.findViewById(R.id.tvTitleSoon)
        val open: View = view.findViewById(R.id.ivTitleOpen)
    }

    private var items: List<Item> = emptyList()

    fun submit(newItems: List<Item>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_read_title, parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.name.text = holder.itemView.context.getString(R.string.read_numbered, position + 1, item.title)
        holder.soon.isVisible = !item.ready
        holder.open.isVisible = item.ready
        holder.itemView.setOnClickListener(if (item.ready) View.OnClickListener { onOpen(item.title) } else null)
        holder.itemView.isClickable = item.ready
    }
}
