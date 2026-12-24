package com.amitdevstudio.dlora.util

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Dlora's own language choice. Android 13+ stores it as the app's language in system settings; older versions
 * keep it in Dlora's preferences and apply it to each screen ([wrap]).
 */
object Lang {
    /** The languages Dlora is translated into. */
    val tags = listOf("en", "ar", "de", "es", "fr", "hi", "in", "ja", "pt-BR", "ru", "tr", "vi", "zh-CN")

    /** "" means the phone's language. */
    fun current(context: Context): String =
        (if (Build.VERSION.SDK_INT >= 33) context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
        else prefs(context).getString(KEY, "").orEmpty())
            // Android reports Indonesian as "id"; its resources use the old code "in".
            .let { if (it == "id" || it.startsWith("id-")) "in" + it.drop(2) else it }

    fun set(activity: Activity, tag: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            prefs(activity).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
    }

    /** Each language in its own words: "Español", "हिन्दी"… */
    fun name(tag: String): String = Locale.forLanguageTag(tag).let { l -> l.getDisplayName(l).replaceFirstChar { it.titlecase(l) } }

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = prefs(base).getString(KEY, "").orEmpty().ifEmpty { return base }
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
        return base.createConfigurationContext(config)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private const val KEY = "language"
}
