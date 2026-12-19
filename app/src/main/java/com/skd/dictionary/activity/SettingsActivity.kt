package com.skd.dictionary.activity

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.skd.dictionary.R
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.Glass
import com.skd.dictionary.utils.Profile
import com.skd.dictionary.utils.SavedTranslations
import com.skd.dictionary.utils.VersionLook
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.roundToInt

/** The settings: theme, pencil thickness, profile, voice and the saved translations. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: AppSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_settings)
        settings = AppSettings(this)
        setUpWindow()
        findViewById<View>(R.id.btnSettingsBack).setOnClickListener { finish() }
    }
    private fun setUpWindow() {
        // Dark status and navigation bar icons on the light theme, light ones on the dark.
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = night != Configuration.UI_MODE_NIGHT_YES
            isAppearanceLightNavigationBars = night != Configuration.UI_MODE_NIGHT_YES
        }

        // Switching theme rebuilds the screen in the same window, and Android 15 then lays it
        // out between the system bars again. These older flags keep it edge to edge.
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = window.decorView.systemUiVisibility or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        val header = findViewById<View>(R.id.viewHeader)
        VersionLook.applyBars(this, header, null)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot)) { root, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            // The title bar's colour runs up behind the status bar.
            header.setPadding(header.paddingLeft, bars.top, header.paddingRight, 0)
            header.updateLayoutParams {
                height = bars.top + resources.getDimensionPixelSize(R.dimen.header_height)
            }
            root.setPadding(bars.left, 0, bars.right, max(bars.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }
    }
}
