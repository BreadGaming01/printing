package com.boardified.printing.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.boardified.printing.domain.AppLanguage
import com.boardified.printing.domain.ColorMode
import com.boardified.printing.domain.DarknessPreset
import com.boardified.printing.domain.DuplexMode
import com.boardified.printing.domain.EnhancementMode
import com.boardified.printing.domain.MotionPreference
import com.boardified.printing.domain.Orientation
import com.boardified.printing.domain.PagesPerSheet
import com.boardified.printing.domain.PaperSize
import com.boardified.printing.domain.PrintQuality
import com.boardified.printing.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "boardified_settings")

data class AppSettings(
    val defaultPrinterId: String? = null,
    val defaultPaper: PaperSize = PaperSize.A4,
    val defaultOrientation: Orientation = Orientation.PORTRAIT,
    val defaultDarknessPreset: DarknessPreset = DarknessPreset.ORIGINAL,
    val defaultMode: EnhancementMode = EnhancementMode.TEXT,
    val defaultGrayscale: Boolean = true,
    val defaultQuality: PrintQuality = PrintQuality.NORMAL,
    val defaultDuplex: DuplexMode = DuplexMode.SINGLE_SIDED,
    val defaultMarginMm: Float = 8f,
    val defaultPagesPerSheet: PagesPerSheet = PagesPerSheet.ONE,
    val autoReconnect: Boolean = true,
    val discoverNetwork: Boolean = true,
    val discoverUsb: Boolean = true,
    val showThumbnails: Boolean = true,
    val historyRetentionDays: Int = 90,
    val motion: MotionPreference = MotionPreference.SYSTEM,
    val haptics: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val onboardingDone: Boolean = false
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val defaultPrinter = stringPreferencesKey("default_printer")
        val paper = stringPreferencesKey("default_paper")
        val orientation = stringPreferencesKey("default_orientation")
        val darkness = stringPreferencesKey("default_darkness")
        val mode = stringPreferencesKey("default_mode")
        val grayscale = booleanPreferencesKey("default_grayscale")
        val quality = stringPreferencesKey("default_quality")
        val duplex = stringPreferencesKey("default_duplex")
        val margin = floatPreferencesKey("default_margin")
        val pagesPerSheet = stringPreferencesKey("default_pages_per_sheet")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")
        val discoverNetwork = booleanPreferencesKey("discover_network")
        val discoverUsb = booleanPreferencesKey("discover_usb")
        val showThumbnails = booleanPreferencesKey("show_thumbnails")
        val retention = intPreferencesKey("history_retention")
        val motion = stringPreferencesKey("motion")
        val haptics = booleanPreferencesKey("haptics")
        val theme = stringPreferencesKey("theme")
        val language = stringPreferencesKey("language")
        val onboarding = booleanPreferencesKey("onboarding_done")
        val lastCacheCleanup = longPreferencesKey("last_cache_cleanup")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            defaultPrinterId = prefs[Keys.defaultPrinter],
            defaultPaper = PaperSize.fromLabel(prefs[Keys.paper]),
            defaultOrientation = Orientation.fromLabel(prefs[Keys.orientation]),
            defaultDarknessPreset = DarknessPreset.fromLabel(prefs[Keys.darkness]),
            defaultMode = EnhancementMode.fromLabel(prefs[Keys.mode]),
            defaultGrayscale = prefs[Keys.grayscale] ?: true,
            defaultQuality = PrintQuality.fromLabel(prefs[Keys.quality]),
            defaultDuplex = DuplexMode.fromLabel(prefs[Keys.duplex]),
            defaultMarginMm = prefs[Keys.margin] ?: 8f,
            defaultPagesPerSheet = PagesPerSheet.fromLabel(prefs[Keys.pagesPerSheet]),
            autoReconnect = prefs[Keys.autoReconnect] ?: true,
            discoverNetwork = prefs[Keys.discoverNetwork] ?: true,
            discoverUsb = prefs[Keys.discoverUsb] ?: true,
            showThumbnails = prefs[Keys.showThumbnails] ?: true,
            historyRetentionDays = prefs[Keys.retention] ?: 90,
            motion = prefs[Keys.motion]?.let { name -> MotionPreference.entries.firstOrNull { it.name == name } }
                ?: MotionPreference.SYSTEM,
            haptics = prefs[Keys.haptics] ?: true,
            theme = prefs[Keys.theme]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                ?: ThemeMode.SYSTEM,
            language = AppLanguage.fromCode(prefs[Keys.language]),
            onboardingDone = prefs[Keys.onboarding] ?: false
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = snapshot()
        val next = transform(current)
        context.settingsDataStore.edit { prefs ->
            next.defaultPrinterId?.let { prefs[Keys.defaultPrinter] = it } ?: prefs.remove(Keys.defaultPrinter)
            prefs[Keys.paper] = next.defaultPaper.label
            prefs[Keys.orientation] = next.defaultOrientation.name
            prefs[Keys.darkness] = next.defaultDarknessPreset.name
            prefs[Keys.mode] = next.defaultMode.name
            prefs[Keys.grayscale] = next.defaultGrayscale
            prefs[Keys.quality] = next.defaultQuality.name
            prefs[Keys.duplex] = next.defaultDuplex.name
            prefs[Keys.margin] = next.defaultMarginMm
            prefs[Keys.pagesPerSheet] = next.defaultPagesPerSheet.name
            prefs[Keys.autoReconnect] = next.autoReconnect
            prefs[Keys.discoverNetwork] = next.discoverNetwork
            prefs[Keys.discoverUsb] = next.discoverUsb
            prefs[Keys.showThumbnails] = next.showThumbnails
            prefs[Keys.retention] = next.historyRetentionDays
            prefs[Keys.motion] = next.motion.name
            prefs[Keys.haptics] = next.haptics
            prefs[Keys.theme] = next.theme.name
            prefs[Keys.language] = next.language.code
            prefs[Keys.onboarding] = next.onboardingDone
        }
    }

    private suspend fun snapshot(): AppSettings {
        var value = AppSettings()
        context.settingsDataStore.edit { prefs ->
            value = AppSettings(
                defaultPrinterId = prefs[Keys.defaultPrinter],
                defaultPaper = PaperSize.fromLabel(prefs[Keys.paper]),
                defaultOrientation = Orientation.fromLabel(prefs[Keys.orientation]),
                defaultDarknessPreset = DarknessPreset.fromLabel(prefs[Keys.darkness]),
                defaultMode = EnhancementMode.fromLabel(prefs[Keys.mode]),
                defaultGrayscale = prefs[Keys.grayscale] ?: true,
                defaultQuality = PrintQuality.fromLabel(prefs[Keys.quality]),
                defaultDuplex = DuplexMode.fromLabel(prefs[Keys.duplex]),
                defaultMarginMm = prefs[Keys.margin] ?: 8f,
                defaultPagesPerSheet = PagesPerSheet.fromLabel(prefs[Keys.pagesPerSheet]),
                autoReconnect = prefs[Keys.autoReconnect] ?: true,
                discoverNetwork = prefs[Keys.discoverNetwork] ?: true,
                discoverUsb = prefs[Keys.discoverUsb] ?: true,
                showThumbnails = prefs[Keys.showThumbnails] ?: true,
                historyRetentionDays = prefs[Keys.retention] ?: 90,
                motion = prefs[Keys.motion]?.let { name -> MotionPreference.entries.firstOrNull { it.name == name } }
                    ?: MotionPreference.SYSTEM,
                haptics = prefs[Keys.haptics] ?: true,
                theme = prefs[Keys.theme]?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                    ?: ThemeMode.SYSTEM,
                language = AppLanguage.fromCode(prefs[Keys.language]),
                onboardingDone = prefs[Keys.onboarding] ?: false
            )
        }
        return value
    }
}
