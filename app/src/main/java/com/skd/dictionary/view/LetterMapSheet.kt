package com.skd.dictionary.view

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.skd.dictionary.R
import com.skd.dictionary.utils.Alphabet
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.ui.Segment
import com.skd.dictionary.ui.SegmentSwitch
import com.skd.dictionary.ui.WordbloomTheme

/**
 * The letter map, as a tall sheet rising from the bottom: every letter of a language as a
 * stepping stone, with a star on the ones that have been finished.
 */
class LetterMapSheet(
    context: Context,
    private val alphabet: Alphabet,
    private var group: Int,
    private val selected: Int,
    private val settings: AppSettings,
    private val onPick: (group: Int, index: Int) -> Unit
) {

    private val dialog = BottomSheetDialog(context)
    private val view = LayoutInflater.from(dialog.context).inflate(R.layout.sheet_letter_map, null)
    private val map = view.findViewById<LetterMapView>(R.id.letterMap)
    /** The group the switch shows as chosen. */
    private val chosen = mutableIntStateOf(group)

    fun show() {
        val height = (dialog.context.resources.displayMetrics.heightPixels * SHEET_SHARE).toInt()
        view.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
        view.findViewById<View>(R.id.btnMapClose).setOnClickListener { dialog.dismiss() }

        setUpGroups()
        map.onLetterClick = { index ->
            dialog.dismiss()
            onPick(group, index)
        }
        showGroup()

        dialog.setContentView(view)
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        // The map scrolls up and down, so dragging the sheet would fight with it.
        dialog.behavior.isDraggable = false
        com.skd.dictionary.utils.Glass.style(dialog)
        dialog.show()
    }

    fun dismiss() = dialog.dismiss()

    /** The switch between groups (ABC / abc, Vowels / Consonants), when there are two. */
    private fun setUpGroups() {
        val switch = view.findViewById<ComposeView>(R.id.toggleGroup)
        val groups = alphabet.groups
        switch.visibility = if (groups.size > 1) View.VISIBLE else View.GONE
        if (groups.size < 2) return
        val context = dialog.context
        val sides = listOf(
            Segment(context.getString(groups[0].label), "btnGroupFirst"),
            Segment(context.getString(groups[1].label), "btnGroupSecond"),
        )
        // The sheet is a dialog of its own: Compose in it lives as long as the dialog does
        view.setViewTreeLifecycleOwner(dialog)
        view.setViewTreeSavedStateRegistryOwner(dialog)
        switch.setContent {
            WordbloomTheme {
                SegmentSwitch(sides, chosen.intValue, onChoose = {
                    chosen.intValue = it
                    group = it
                    showGroup()
                })
            }
        }
    }

    private fun showGroup() {
        val letters = alphabet.groups[group].letters
        val done = settings.finishedLetters(alphabet.name)
        map.show(letters, done, if (group == selectedGroup) selected else -1, alphabet.locales.first())

        val finished = letters.count { it.glyph in done }
        view.findViewById<TextView>(R.id.tvMapStars).text =
            dialog.context.getString(R.string.star_progress, finished, letters.size)

        // Start the view at the selected letter, a little way down from the top.
        val scroll = view.findViewById<ScrollView>(R.id.scrollMap)
        val target = if (group == selectedGroup) selected else 0
        scroll.post { scroll.scrollTo(0, (map.centerY(target) - scroll.height / 3f).toInt().coerceAtLeast(0)) }
    }

    private val selectedGroup = group

    private companion object {
        const val SHEET_SHARE = 0.92f
    }
}
