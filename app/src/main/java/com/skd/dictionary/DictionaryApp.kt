package com.skd.dictionary

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.skd.dictionary.utils.AppSettings

class DictionaryApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Before any screen is created, so none of them is first drawn in the wrong theme.
        AppCompatDelegate.setDefaultNightMode(AppSettings(this).themeMode)
    }
}
