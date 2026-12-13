package com.skd.dictionary.activity

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.skd.dictionary.R
import com.skd.dictionary.utils.SplashTimeline
import com.skd.dictionary.view.SplashLogoView

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private val openApp = Runnable {
        startActivity(Intent(this, DictionaryActivity::class.java))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge: the white page fills the screen, behind the system bars too
        enableEdgeToEdge()

        // The page is white in both themes, like the logo, so the system icons must be dark
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        setContentView(R.layout.activity_splash)
        // Prevent the footer from being hidden behind the navigation bar on
        // devices with a gesture bar or on-screen buttons.
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.splashRoot)) { view, insets ->
            val navBar = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.setPadding(0, 0, 0, navBar.bottom)
            insets
        }

        findViewById<SplashLogoView>(R.id.splashLogo).apply {
            play()
            postDelayed(openApp, SplashTimeline.DURATION)
        }
    }

    override fun onDestroy() {
        // Without this a splash that was closed or rotated would still open the app later
        findViewById<SplashLogoView>(R.id.splashLogo).removeCallbacks(openApp)
        super.onDestroy()
    }
}
