package com.skd.dictionary.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R

/**
 * The story or poem titles of the Read tab. A title without text yet cannot be opened. A locked
 * title shows a lock and its price in coins; a tap on it asks to unlock it.
 */
class ReadTitleAdapter(private val onOpen: (String) -> Unit) :
    RecyclerView.Adapter<ReadTitleAdapter.Holder>() {

    data class Item(val title: String, val ready: Boolean, val cost: Int = 0)

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvTitleName)
        val soon: View = view.findViewById(R.id.tvTitleSoon)
        val open: View = view.findViewById(R.id.ivTitleOpen)
        val lock: TextView = view.findViewById(R.id.tvTitleLock)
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
        val locked = item.ready && item.cost > 0
        holder.soon.isVisible = !item.ready
        holder.open.isVisible = item.ready && !locked
        holder.lock.isVisible = locked
        if (locked) {
            holder.lock.text = holder.itemView.context.resources
                .getQuantityString(R.plurals.coin_lock, item.cost, item.cost)
        }
        holder.itemView.setOnClickListener(if (item.ready) View.OnClickListener { onOpen(item.title) } else null)
        holder.itemView.isClickable = item.ready
    }
}
