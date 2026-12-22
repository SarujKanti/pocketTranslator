package com.skd.dictionary.fragment

import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.skd.dictionary.R
import com.skd.dictionary.utils.DrawingSpec
import com.skd.dictionary.view.ColourPictureView

/**
 * The Colouring section of the Read tab: a grid of pictures, each shown in colour with its name.
 * Tapping one opens it to colour in.
 */
class ColourPictures(private val onPick: (DrawingSpec) -> Unit) : RecyclerView.Adapter<ColourPictures.Holder>() {

    private var pictures: List<DrawingSpec> = emptyList()

    fun submit(list: List<DrawingSpec>) {
        pictures = list
        @Suppress("NotifyDataSetChanged")
        notifyDataSetChanged()
    }

    class Holder(val card: LinearLayout, val picture: ColourPictureView, val name: TextView) : RecyclerView.ViewHolder(card)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val context = parent.context
        val density = context.resources.displayMetrics.density
        fun dp(v: Float) = (v * density).toInt()
        val picture = ColourPictureView(context).apply {
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val name = AppCompatTextView(context).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            maxLines = 1
        }
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundResource(R.drawable.bg_game_card)
            setPadding(dp(10f), dp(10f), dp(10f), dp(8f))
            isClickable = true
            isFocusable = true
            addView(picture, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(name, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4f)
            })
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(5f), dp(5f), dp(5f), dp(5f))
            }
        }
        return Holder(card, picture, name)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val spec = pictures[position]
        holder.picture.show(spec, coloured = true)
        holder.name.text = spec.thing.replaceFirstChar { it.uppercase() }
        holder.card.contentDescription = spec.thing
        holder.card.setOnClickListener { onPick(spec) }
    }

    override fun getItemCount() = pictures.size

    companion object {
        /**
         * The pictures for an age group: Nursery gets the simple ones (few parts to colour), LKG a
         * few more, UKG and up every picture. Simplest first.
         */
        /**
         * Each class has its own pictures, never another class's: Nursery the one-colour shapes
         * (free colouring), LKG the two-colour pictures (copy with a few crayons), UKG the
         * pictures of three colours or more (copy with every crayon).
         */
        fun forLevel(all: Collection<DrawingSpec>, level: String): List<DrawingSpec> =
            com.skd.dictionary.utils.ColourLevels.pictures(all, level)
            return all.filter { it.paintParts.size in 1..most }.sortedBy { it.paintParts.size }
        }
    }
}
