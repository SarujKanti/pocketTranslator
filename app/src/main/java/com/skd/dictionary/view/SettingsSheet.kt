package com.skd.dictionary.view

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.skd.dictionary.R
import com.skd.dictionary.utils.AppSettings
import kotlin.math.roundToInt

/** The settings, as a sheet rising from the bottom of the screen. */
class SettingsSheet(
    context: Context,
    private val settings: AppSettings,
    private val onPencilChanged: (Int) -> Unit,
    private val onVoiceSettings: () -> Unit,
    private val onClearSaved: () -> Unit
) {

    private val dialog = BottomSheetDialog(context)
    private val view = LayoutInflater.from(dialog.context).inflate(R.layout.sheet_settings, null)

    private val themes = listOf(
        Theme(R.id.btnThemeDefault, R.string.theme_default, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM),
        Theme(R.id.btnThemeLight, R.string.theme_light, AppCompatDelegate.MODE_NIGHT_NO),
        Theme(R.id.btnThemeDark, R.string.theme_dark, AppCompatDelegate.MODE_NIGHT_YES)
    )
    private val pencilButtons = intArrayOf(
        R.id.btnPencil1, R.id.btnPencil2, R.id.btnPencil3, R.id.btnPencil4, R.id.btnPencil5
    )

    fun show() {
        setUpTheme()
        setUpPencil()
        view.findViewById<View>(R.id.rowVoice).setOnClickListener {
            dialog.dismiss()
            onVoiceSettings()
        }
        view.findViewById<View>(R.id.rowClearSaved).setOnClickListener {
            dialog.dismiss()
            onClearSaved()
        }

        dialog.setContentView(view)
        // Fully open at once: a half-open sheet would hide the lower rows in landscape.
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.behavior.skipCollapsed = true
        com.skd.dictionary.utils.VersionLook.dialog(dialog)
        dialog.show()
    }

    fun dismiss() = dialog.dismiss()

    private fun setUpTheme() {
        val current = themes.firstOrNull { it.mode == settings.themeMode } ?: themes.first()
        view.findViewById<TextView>(R.id.tvThemeValue).setText(current.label)
        expandable(R.id.rowTheme, R.id.optionsTheme, R.id.ivThemeChevron)

        val group = view.findViewById<RadioGroup>(R.id.optionsTheme)
        group.check(current.button)
        group.setOnCheckedChangeListener { _, checkedId ->
            val picked = themes.first { it.button == checkedId }
            settings.themeMode = picked.mode
            // Changing the theme rebuilds the screen, so the sheet has to be gone first.
            dialog.dismiss()
            AppCompatDelegate.setDefaultNightMode(picked.mode)
        }
    }

    private fun setUpPencil() {
        expandable(R.id.rowPencil, R.id.optionsPencil, R.id.ivPencilChevron)
        val group = view.findViewById<RadioGroup>(R.id.groupPencil)
        group.check(pencilButtons[settings.pencilThickness - 1])
        group.setOnCheckedChangeListener { _, checkedId ->
            val level = pencilButtons.indexOf(checkedId) + 1
            settings.pencilThickness = level
            showPencil(level)
            onPencilChanged(level)
        }
        showPencil(settings.pencilThickness)
    }

    private fun showPencil(level: Int) {
        val context = view.context
        view.findViewById<TextView>(R.id.tvPencilValue).text =
            context.getString(R.string.pencil_level, level, AppSettings.PENCIL_LEVELS)
        val height = PREVIEW_DP * AppSettings.pencilScale(level) * context.resources.displayMetrics.density
        view.findViewById<View>(R.id.viewPencilPreview).updateLayoutParams {
            this.height = height.roundToInt()
        }
    }

    /** Tapping the row opens or closes the choices under it. */
    private fun expandable(rowId: Int, optionsId: Int, chevronId: Int) {
        val options = view.findViewById<View>(optionsId)
        val chevron = view.findViewById<ImageView>(chevronId)
        view.findViewById<View>(rowId).setOnClickListener {
            options.isVisible = !options.isVisible
            chevron.rotation = if (options.isVisible) 180f else 0f
        }
    }

    private class Theme(val button: Int, val label: Int, val mode: Int)

    private companion object {
        /** Height of the preview line at the middle thickness. */
        const val PREVIEW_DP = 12f
    }
}
