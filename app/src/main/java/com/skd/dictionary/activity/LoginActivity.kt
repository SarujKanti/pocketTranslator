package com.skd.dictionary.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.skd.dictionary.R
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.GrownUp
import com.skd.dictionary.view.SplashLogoView

/**
 * The grown-up's Gmail sign-in. It shows once, after the first splash, and can be skipped; opened from the coins
 * ([EXTRA_REQUIRED]) it can only be left with Back, since coins need an account.
 */
class LoginActivity : AppCompatActivity() {

    // Very big letters in the phone's settings are held to a size the screens fit
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.KidScale.wrap(newBase))
    }


    private val required: Boolean
        get() = intent.getBooleanExtra(EXTRA_REQUIRED, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        // The glass backdrop fills the screen behind the system bars; only the card keeps clear of them
        val root = findViewById<android.view.View>(R.id.loginScroll)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }

        findViewById<SplashLogoView>(R.id.loginLogo).showStill()
        if (savedInstanceState == null) {
            // The card rises into place and fades in
            findViewById<android.view.View>(R.id.loginCard).apply {
                alpha = 0f
                translationY = 24 * resources.displayMetrics.density
                animate().alpha(1f).translationY(0f).setDuration(420).setStartDelay(80).start()
            }
        }
        val skip = findViewById<TextView>(R.id.btnLoginSkip)
        if (required) {
            // Opened from the profile, the usual welcome words suit better than the ones about coins
            if (!intent.getBooleanExtra(EXTRA_FOR_PROFILE, false)) {
                findViewById<TextView>(R.id.tvLoginMessage).setText(R.string.login_required)
            }
            skip.setText(R.string.login_back)
        }
        skip.setOnClickListener { leave(signedIn = false) }
        // Back leaves the screen as Skip does
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave(signedIn = false)
        })

        val google = findViewById<TextView>(R.id.btnLoginGoogle)
        val progress = findViewById<android.view.View>(R.id.progressLogin)
        google.setOnClickListener {
            GrownUp.ask(this) {
                google.isEnabled = false
                progress.isVisible = true
                showNotice(null)
                Account.signIn(this) { result ->
                    if (isFinishing || isDestroyed) return@signIn
                    google.isEnabled = true
                    progress.isVisible = false
                    when (result) {
                        Account.Result.SIGNED_IN -> leave(signedIn = true)
                        Account.Result.CANCELLED -> Unit
                        Account.Result.NOT_SET_UP -> showNotice(R.string.login_not_set_up)
                        Account.Result.NO_ACCOUNT -> showNotice(R.string.login_no_account)
                        Account.Result.FAILED -> showNotice(R.string.login_failed)
                    }
                }
            }
        }
    }

    private fun showNotice(text: Int?) {
        findViewById<TextView>(R.id.tvLoginNotice).apply {
            isVisible = text != null
            if (text != null) setText(text)
        }
    }

    private fun leave(signedIn: Boolean) {
        if (signedIn) {
            val email = Account.email(this).orEmpty()
            Toast.makeText(this, getString(R.string.login_done, email), Toast.LENGTH_LONG).show()
        }
        if (required) {
            setResult(if (signedIn) Activity.RESULT_OK else Activity.RESULT_CANCELED)
        } else {
            // Shown once: from now on the splash goes straight to the app
            AppSettings(this).welcomeSeen = true
            startActivity(Intent(this, DictionaryActivity::class.java))
        }
        finish()
    }

    companion object {
        const val EXTRA_REQUIRED = "required"
        const val EXTRA_FOR_PROFILE = "for_profile"

        /** After the splash: the welcome screen on the first launch only, then always the app. */
        fun afterSplash(context: Context): Intent =
            if (AppSettings(context).welcomeSeen || Account.isSignedIn(context)) {
                Intent(context, DictionaryActivity::class.java)
            } else {
                Intent(context, LoginActivity::class.java)
            }
    }
}
