package io.github.anasdahrog0.onecleanpro

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Tiny settings store. Nothing here leaves the device. */
object Prefs {

    private const val FILE = "onecleanpro"
    private const val KEY_APPS = "selected_packages"
    private const val KEY_EXCLUDED = "excluded_packages"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_LANG = "app_language"
    private const val KEY_OVERLAY_ASKED = "overlay_asked"
    private const val KEY_DRY = "dry_run"

    private fun sp(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun selected(context: Context): Set<String> =
        sp(context).getStringSet(KEY_APPS, emptySet())?.toSet() ?: emptySet()

    fun setSelected(context: Context, packages: Set<String>) {
        sp(context).edit { putStringSet(KEY_APPS, HashSet(packages)) }
    }

    /** Apps he never wants touched, whatever else is selected. */
    fun excluded(context: Context): Set<String> =
        sp(context).getStringSet(KEY_EXCLUDED, emptySet())?.toSet() ?: emptySet()

    fun setExcluded(context: Context, packages: Set<String>) {
        sp(context).edit { putStringSet(KEY_EXCLUDED, HashSet(packages)) }
    }

    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    const val LANG_AR = "ar"
    const val LANG_EN = "en"

    fun theme(context: Context): String = sp(context).getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM

    fun setTheme(context: Context, value: String) {
        sp(context).edit { putString(KEY_THEME, value) }
    }

    fun language(context: Context): String = sp(context).getString(KEY_LANG, LANG_AR) ?: LANG_AR

    fun setLanguage(context: Context, value: String) {
        sp(context).edit { putString(KEY_LANG, value) }
    }

    fun overlayAsked(context: Context): Boolean = sp(context).getBoolean(KEY_OVERLAY_ASKED, false)

    fun setOverlayAsked(context: Context, value: Boolean) {
        sp(context).edit { putBoolean(KEY_OVERLAY_ASKED, value) }
    }

    fun dryRun(context: Context): Boolean = sp(context).getBoolean(KEY_DRY, false)

    fun setDryRun(context: Context, value: Boolean) {
        sp(context).edit { putBoolean(KEY_DRY, value) }
    }

}
