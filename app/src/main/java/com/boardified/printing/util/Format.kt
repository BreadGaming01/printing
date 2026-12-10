package com.boardified.printing.util

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.text.DateFormat
import java.util.Date
import java.util.Locale

object Format {
    fun bytes(size: Long): String = when {
        size < 1024 -> "$size B"
        size < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", size / 1024f)
        size < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", size / (1024f * 1024f))
        else -> String.format(Locale.US, "%.2f GB", size / (1024f * 1024f * 1024f))
    }

    fun dateTime(epochMillis: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochMillis))

    fun date(epochMillis: Long): String =
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(epochMillis))

    fun relative(epochMillis: Long, now: Long = System.currentTimeMillis()): String {
        val diff = (now - epochMillis).coerceAtLeast(0)
        val minutes = diff / 60000
        val hours = diff / 3_600_000
        val days = diff / 86_400_000
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            hours < 24 -> "$hours h ago"
            days < 7 -> "$days d ago"
            else -> date(epochMillis)
        }
    }
}

object LocaleHelper {
    fun wrap(context: Context, languageCode: String?): Context {
        if (languageCode.isNullOrBlank() || languageCode == "system") return context
        val locale = Locale.forLanguageTag(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }
}

/**
 * Persists the chosen language in plain SharedPreferences so that it is available in
 * attachBaseContext before DataStore has finished loading.
 */
object LocaleStore {
    private const val PREFS = "boardified_locale"
    private const val KEY = "code"

    fun set(context: Context, code: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, code).apply()
    }

    fun current(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "system") ?: "system"

    fun wrap(context: Context): Context = LocaleHelper.wrap(context, current(context))
}
