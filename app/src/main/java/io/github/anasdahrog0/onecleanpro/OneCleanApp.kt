package io.github.anasdahrog0.onecleanpro

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Applies his two saved choices before any screen is built: the theme and the language. */
class OneCleanApp : Application() {

    override fun onCreate() {
        super.onCreate()
        applyTheme(Prefs.theme(this))
        applyLanguage(Prefs.language(this))
    }

    companion object {

        fun applyTheme(mode: String) {
            AppCompatDelegate.setDefaultNightMode(
                when (mode) {
                    Prefs.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                    Prefs.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
            )
        }

        fun applyLanguage(tag: String) {
            val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            if (current != tag) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }
        }
    }
}
