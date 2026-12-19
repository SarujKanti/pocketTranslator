package com.skd.dictionary.utils

import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.graphics.ColorUtils
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.skd.dictionary.R

/**
 * The glass look of every message box and sheet: a rounded pane with a light rim and a soft sheen
 * along its top, only faintly see-through so its words stay easy to read. Where the phone can blur
 * what is behind a window (Android 12 and later, with blur on) the page behind is blurred too.
 */
object Glass {

    private const val CORNER_DP = 28f
    private const val SIDE_INSET_DP = 20f
    private const val BLUR_PX = 36

    /** A message box builder with the app's dialog colours; pass what it makes to [style]. */
    fun alert(context: Context): MaterialAlertDialogBuilder =
        MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_Dictionary_GlassDialog)

    /** Call just before [dialog], a message box or a bottom sheet, is shown. */
    fun style(dialog: Dialog) {
        val window = dialog.window ?: return
        val context = dialog.context
        val frosted = canBlur(context)
        if (frosted) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.also { it.blurBehindRadius = BLUR_PX }
        }
        window.setDimAmount(0.42f)
        val density = context.resources.displayMetrics.density
        if (dialog is BottomSheetDialog) {
            val top = CORNER_DP * density
            // The sheet's own background is put back when it first lays out, so wait for that
            dialog.setOnShowListener {
                dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                    ?.background = pane(context, floatArrayOf(top, top, top, top, 0f, 0f, 0f, 0f))
            }
        } else {
            val corner = CORNER_DP * density
            val inset = (SIDE_INSET_DP * density).toInt()
            window.setBackgroundDrawable(
                InsetDrawable(pane(context, FloatArray(8) { corner }), inset, 0, inset, 0)
            )
        }
    }

    /** True when the phone can blur the page behind a window. */
    private fun canBlur(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true

    private fun isDark(context: Context) =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /** The glass pane itself: tinted fill, a sheen fading down from the top, and a rim. */
    private fun pane(context: Context, radii: FloatArray): LayerDrawable {
        val dark = isDark(context)
        val density = context.resources.displayMetrics.density
        val base = if (dark) 0x1B2233 else 0xFFFFFF
        // Nearly solid: the words must read easily over whatever is behind
        val alpha = if (dark) 0xF4 else 0xF7
        val fill = GradientDrawable().apply {
            setColor(ColorUtils.setAlphaComponent(0xFF000000.toInt() or base, alpha))
            cornerRadii = radii
            setStroke(
                density.toInt().coerceAtLeast(1),
                if (dark) 0x40FFFFFF else 0xCCFFFFFF.toInt()
            )
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(if (dark) 0x22FFFFFF else 0x66FFFFFF, 0x00FFFFFF)
        ).apply { cornerRadii = radii }
        return LayerDrawable(arrayOf(fill, sheen))
    }
}
