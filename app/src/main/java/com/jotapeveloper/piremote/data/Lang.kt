package com.jotapeveloper.piremote.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * The app's own language (web: Language page). Android 13+ keeps it per
 * app; before, it is stored here and applied when an activity starts.
 */
object Lang {
    val ALL = listOf("en", "es", "de", "fr", "pt", "zh")
    val NAMES = mapOf("en" to "English", "es" to "Español", "de" to "Deutsch", "fr" to "Français", "pt" to "Português", "zh" to "中文")

    private fun store(ctx: Context) = ctx.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    /** The chosen one, or null for the phone's. */
    fun chosen(ctx: Context): String? =
        if (Build.VERSION.SDK_INT >= 33) ctx.getSystemService(LocaleManager::class.java).applicationLocales.get(0)?.language
        else store(ctx).getString("lang", null)

    fun set(activity: Activity, tag: String?) {
        if (Build.VERSION.SDK_INT >= 33) {
            // the system recreates the activity
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            store(activity).edit().putString("lang", tag).apply()
            activity.recreate()
        }
    }

    /** Before Android 13: the stored language over the base context. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = store(base).getString("lang", null) ?: return base
        val cfg = base.resources.configuration
        cfg.setLocale(Locale.forLanguageTag(tag))
        return base.createConfigurationContext(cfg)
    }
}
