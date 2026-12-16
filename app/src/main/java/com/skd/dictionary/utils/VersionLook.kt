package com.skd.dictionary.utils

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.skd.dictionary.R

/**
 * Gives the app the look of the Android version it runs on.
 * - Android 7 to 11: the app's own plain look.
 * - Android 12 to 15: Material You, so the top bar and the tab bar take the soft colours
 *   the phone made from its wallpaper. Text keeps the app's own colours, so it stays readable.
 * - Android 16 and later: the frosted glass look, with see-through bars and sheets that blur
 *   what is behind them. If the phone has blur turned off, the sheets stay solid.
 */
object VersionLook {
    enum class Tier { PLAIN, MATERIAL_YOU, GLASS }

    fun tierFor(sdk: Int): Tier = when {
        sdk >= 36 -> Tier.GLASS
        sdk >= Build.VERSION_CODES.S -> Tier.MATERIAL_YOU
        else -> Tier.PLAIN
    }

    val tier: Tier get() = tierFor(Build.VERSION.SDK_INT)

    private fun isDark(context: Context) =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** The wallpaper-based bar colour on Android 12+, or the app's own surface colour. */
    private fun barColor(context: Context): Int {
        val own = ContextCompat.getColor(context, R.color.surface)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return own
        val system = ContextCompat.getColor(
            context,
            if (isDark(context)) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_50
        )
        // Mostly the app's colour, with a touch of the phone's own, so brand colours still fit.
        return ColorUtils.blendARGB(own, system, 0.6f)
    }

    /** The top bar and the tab bar of the main screen. */
    fun applyBars(activity: Activity, header: View?, tabBar: BottomNavigationView?) {
        if (tier == Tier.PLAIN) return
        val dark = isDark(activity)
        var color = barColor(activity)
        if (tier == Tier.GLASS) color = ColorUtils.setAlphaComponent(color, if (dark) 0xD9 else 0xCC)
        val edge = if (dark) Color.argb(40, 255, 255, 255) else Color.argb(60, 255, 255, 255)
        header?.background = glassShape(activity, color, edge, bottomEdge = true)
        tabBar?.background = glassShape(activity, color, edge, bottomEdge = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val indicator = ContextCompat.getColor(
                activity,
                if (dark) android.R.color.system_accent1_700 else android.R.color.system_accent1_100
            )
            tabBar?.itemActiveIndicatorColor = android.content.res.ColorStateList.valueOf(indicator)
        }
    }

    private fun glassShape(context: Context, fill: Int, edge: Int, bottomEdge: Boolean): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            if (tier == Tier.GLASS) {
                // A thin light line along the edge, like the rim of a glass pane.
                setStroke((context.resources.displayMetrics.density).toInt().coerceAtLeast(1), edge)
            }
        }

    /** Call just before a dialog or a sheet is shown. */
    fun dialog(dialog: Dialog) {
        if (tier != Tier.GLASS || Build.VERSION.SDK_INT < 31) return
        val window = dialog.window ?: return
        val wm = dialog.context.getSystemService(WindowManager::class.java)
        if (wm?.isCrossWindowBlurEnabled != true) return
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.also { it.blurBehindRadius = 40 }
        window.setDimAmount(0.25f)
        if (dialog is BottomSheetDialog) {
            dialog.setOnShowListener {
                val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                sheet?.backgroundTintList = android.content.res.ColorStateList.valueOf(
                    ColorUtils.setAlphaComponent(barColor(dialog.context), 0xEB)
                )
            }
        }
    }

    /** The window background of a dialog, kept for tests. */
    internal fun solid(color: Int) = ColorDrawable(color)
}
