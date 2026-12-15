package com.skd.dictionary.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.skd.dictionary.R
import com.skd.dictionary.utils.Account

/**
 * The grown-up's Gmail sign-in. After the splash it can be skipped; opened from the coins
 * ([EXTRA_REQUIRED]) it can only be left with Back, since coins need an account.
 */
class LoginActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.skd.dictionary.utils.ScreenScale.wrap(newBase))
    }

    private val required: Boolean
        get() = intent.getBooleanExtra(EXTRA_REQUIRED, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_login)
        val root = findViewById<android.view.View>(R.id.loginRoot)
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.updatePadding(top = bars.top, bottom = bars.bottom)
            insets
        }

        val skip = findViewById<TextView>(R.id.btnLoginSkip)
        if (required) {
            findViewById<TextView>(R.id.tvLoginMessage).setText(R.string.login_required)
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

    private fun showNotice(text: Int?) {
        findViewById<TextView>(R.id.tvLoginNotice).apply {
            isVisible = text != null
            if (text != null) setText(text)
        }
    }

    private fun leave(signedIn: Boolean) {
        if (required) {
            setResult(if (signedIn) Activity.RESULT_OK else Activity.RESULT_CANCELED)
        } else {
            startActivity(Intent(this, DictionaryActivity::class.java))
        }
        finish()
    }

    companion object {
        const val EXTRA_REQUIRED = "required"

        /** After the splash: the sign-in screen while nobody is signed in, else the app. */
        fun afterSplash(context: Context): Intent =
            if (Account.isSignedIn(context)) Intent(context, DictionaryActivity::class.java)
            else Intent(context, LoginActivity::class.java)
    }
}
