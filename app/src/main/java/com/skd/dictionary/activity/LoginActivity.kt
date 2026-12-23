package com.skd.dictionary.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.appcompat.app.AppCompatActivity
import com.skd.dictionary.R
import com.skd.dictionary.utils.Account
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.ui.LoginScreen
import com.skd.dictionary.ui.LoginState
import com.skd.dictionary.ui.WordbloomTheme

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

    /** What Compose draws; set again as the sign-in moves along. */
    private var state by mutableStateOf<LoginState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Opened from the coins, the words say why an account is needed, and Skip becomes Back;
        // opened from the profile, the usual welcome words suit better
        val message = if (required && !intent.getBooleanExtra(EXTRA_FOR_PROFILE, false)) R.string.login_required
            else R.string.login_message
        state = LoginState(
            message = message,
            skipLabel = if (required) R.string.login_back else R.string.login_skip,
            busy = false,
            notice = null,
            rise = savedInstanceState == null,
        )
        // Back leaves the screen as Skip does
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave(signedIn = false)
        })
        setContent {
            WordbloomTheme {
                state?.let { LoginScreen(it, onGoogle = ::signIn, onSkip = { leave(signedIn = false) }) }
            }
        }
    }

    private fun signIn() {
        state = state?.copy(busy = true, notice = null)
        Account.signIn(this) { result ->
            if (isFinishing || isDestroyed) return@signIn
            state = state?.copy(busy = false)
            when (result) {
                Account.Result.SIGNED_IN -> leave(signedIn = true)
                Account.Result.CANCELLED -> Unit
                Account.Result.NOT_SET_UP -> state = state?.copy(notice = R.string.login_not_set_up)
                Account.Result.NO_ACCOUNT -> state = state?.copy(notice = R.string.login_no_account)
                Account.Result.FAILED -> state = state?.copy(notice = R.string.login_failed)
            }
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
