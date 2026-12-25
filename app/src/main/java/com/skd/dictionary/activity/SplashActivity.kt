package com.skd.dictionary.activity

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.skd.dictionary.R
import com.skd.dictionary.utils.SplashTimeline
import com.skd.dictionary.view.SplashLogoView

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    // Very big letters in the phone's settings are held to a size the screens fit
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.KidScale.wrap(newBase))
    }


    private val openApp = Runnable {
        startActivity(LoginActivity.afterSplash(this))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge: the picture fills the screen, behind the system bars too
        enableEdgeToEdge()

        // The page is light in both themes, like the logo, so the system icons must be dark
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        setContentView(R.layout.activity_splash)
        // Keep the footer above the gesture bar or on-screen buttons. Only the footer moves, so
        // the picture still reaches the bottom of the screen.
        val footer = findViewById<View>(R.id.tvFooter)
        val margin = resources.getDimensionPixelSize(R.dimen.splash_footer_margin)
        ViewCompat.setOnApplyWindowInsetsListener(footer) { view, insets ->
            val navBar = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            view.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                // the bar is usually shorter than the margin that is already there
                bottomMargin = maxOf(margin, navBar.bottom + margin / 3)
            }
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
