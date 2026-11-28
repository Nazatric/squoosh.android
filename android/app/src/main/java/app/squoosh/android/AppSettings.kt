package app.squoosh.android

import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

/**
 * Small, dependency-free settings store.
 *
 * Only plain `SharedPreferences` are used (no DataStore/Hilt) to keep the app
 * tiny and start-up instant. Values are exposed as Compose state so a change on
 * the settings screen re-themes the app immediately, and every write is
 * persisted synchronously enough for the next launch.
 */
class AppSettings(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("squoosh_settings", Context.MODE_PRIVATE)

    var themeMode by mutableStateOf(readThemeMode())
        private set

    var oledBlack by mutableStateOf(prefs.getBoolean(KEY_OLED, false))
        private set

    var dynamicColor by mutableStateOf(prefs.getBoolean(KEY_DYNAMIC, true))
        private set

    var offerSamples by mutableStateOf(prefs.getBoolean(KEY_SAMPLES, true))
        private set

    var askBeforeRemoving by mutableStateOf(prefs.getBoolean(KEY_ASK_REMOVE, true))
        private set

    var defaultFormat by mutableStateOf(readFormat())
        private set

    var defaultQuality by mutableStateOf(prefs.getInt(KEY_QUALITY, 75).coerceIn(1, 100))
        private set

    var defaultResize by mutableStateOf(prefs.getBoolean(KEY_RESIZE, false))
        private set

    var defaultResizePercent by mutableStateOf(prefs.getInt(KEY_RESIZE_PERCENT, 50).coerceIn(5, 100))
        private set

    /** Material You colours need Android 12. */
    val supportsDynamicColor: Boolean get() = Build.VERSION.SDK_INT >= 31

    fun resolveDark(systemDark: Boolean): Boolean = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs.edit().putString(KEY_THEME, mode.name).apply()
    }

    fun updateOledBlack(value: Boolean) {
        oledBlack = value
        prefs.edit().putBoolean(KEY_OLED, value).apply()
    }

    fun updateDynamicColor(value: Boolean) {
        dynamicColor = value
        prefs.edit().putBoolean(KEY_DYNAMIC, value).apply()
    }

    fun updateOfferSamples(value: Boolean) {
        offerSamples = value
        prefs.edit().putBoolean(KEY_SAMPLES, value).apply()
    }

    fun updateAskBeforeRemoving(value: Boolean) {
        askBeforeRemoving = value
        prefs.edit().putBoolean(KEY_ASK_REMOVE, value).apply()
    }

    fun updateDefaultFormat(format: OutputFormat) {
        defaultFormat = format
        prefs.edit().putString(KEY_FORMAT, format.name).apply()
    }

    fun updateDefaultQuality(quality: Int) {
        val clamped = quality.coerceIn(1, 100)
        defaultQuality = clamped
        prefs.edit().putInt(KEY_QUALITY, clamped).apply()
    }

    fun updateDefaultResize(enabled: Boolean) {
        defaultResize = enabled
        prefs.edit().putBoolean(KEY_RESIZE, enabled).apply()
    }

    fun updateDefaultResizePercent(percent: Int) {
        val clamped = percent.coerceIn(5, 100)
        defaultResizePercent = clamped
        prefs.edit().putInt(KEY_RESIZE_PERCENT, clamped).apply()
    }

    /** Encode settings handed to the editor when the app starts. */
    fun defaultEncodeSettings(): EncodeSettings {
        val format = defaultFormat
        return EncodeSettings(
            format = format,
            quality = if (format.supportsQuality) defaultQuality else format.defaultQuality,
            resizeEnabled = defaultResize,
            resizePercent = defaultResizePercent,
        )
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
        themeMode = ThemeMode.SYSTEM
        oledBlack = false
        dynamicColor = true
        offerSamples = true
        askBeforeRemoving = true
        defaultFormat = OutputFormat.WEBP
        defaultQuality = 75
        defaultResize = false
        defaultResizePercent = 50
    }

    // ------------------------------------------------------------- temp storage

    /** Size of the cache directory (share sheets and ZIP export scratch space). */
    fun cacheSizeBytes(): Long = runCatching {
        app.cacheDir.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearCache(): Boolean = runCatching {
        val dir: File = app.cacheDir
        dir.listFiles()?.forEach { it.deleteRecursively() }
        true
    }.getOrDefault(false)

    // ------------------------------------------------------------- preferences

    private fun readThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME, null) ?: return ThemeMode.SYSTEM
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    private fun readFormat(): OutputFormat {
        val stored = prefs.getString(KEY_FORMAT, null) ?: return OutputFormat.WEBP
        return OutputFormat.entries.firstOrNull { it.name == stored } ?: OutputFormat.WEBP
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_OLED = "oled_black"
        const val KEY_DYNAMIC = "dynamic_color"
        const val KEY_SAMPLES = "offer_samples"
        const val KEY_ASK_REMOVE = "ask_before_removing"
        const val KEY_FORMAT = "default_format"
        const val KEY_QUALITY = "default_quality"
        const val KEY_RESIZE = "default_resize"
        const val KEY_RESIZE_PERCENT = "default_resize_percent"
    }
}
