package com.skd.dictionary

import android.app.Application
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.emoji2.bundled.BundledEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat
import com.skd.dictionary.utils.AppSettings
import com.skd.dictionary.utils.TvSupport

class DictionaryApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Before any screen is created, so none of them is first drawn in the wrong theme.
        AppCompatDelegate.setDefaultNightMode(AppSettings(this).themeMode)
        // Android 7 to 11 lack newer emoji (coin, superhero, kite, mango...) and would show
        // empty boxes; this draws them from a font kept in the app. Newer Android is untouched.
        // Android 12 and newer have them all, so there the font is never loaded (less memory, faster start).
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) {
            EmojiCompat.init(BundledEmojiCompatConfig(this).setReplaceAll(false))
        }
        // On Android TV the remote reaches everything that can be tapped, with a ring on the one in focus
        TvSupport.install(this)
    }
}
