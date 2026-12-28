package com.aomdwn.browser

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class AomdwnApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(Prefs.theme(this))
    }

    companion object {
        /** Applies the theme picked in the app: dark, light, or follow the system. */
        fun applyTheme(mode: String) {
            AppCompatDelegate.setDefaultNightMode(
                when (mode) {
                    "dark" -> AppCompatDelegate.MODE_NIGHT_YES
                    "light" -> AppCompatDelegate.MODE_NIGHT_NO
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }
    }
}
