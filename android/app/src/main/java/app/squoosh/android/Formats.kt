package app.squoosh.android

import android.os.Build
import java.util.Locale

/**
 * Output formats. Mirrors the Squoosh web encoders:
 * MozJPEG -> JPEG, OxiPNG -> PNG, WebP, AVIF, Browser GIF -> GIF, QOI.
 * JPEG XL and WebP v2 have no Android platform codec (they ship as WASM on
 * the web), so they are intentionally not listed here.
 */
enum class OutputFormat(
    val label: String,
    val extension: String,
    val mime: String,
    val defaultQuality: Int,
    val supportsQuality: Boolean,
    val supportsLossless: Boolean,
    val minSdk: Int,
    val note: String,
) {
    JPEG("JPEG (MozJPEG)", "jpg", "image/jpeg", 75, true, false, 26, "Universal photo format"),
    PNG("PNG (OxiPNG)", "png", "image/png", 100, false, true, 26, "Lossless, transparency"),
    WEBP("WebP", "webp", "image/webp", 75, true, true, 26, "Best size/quality balance"),
    AVIF("AVIF", "avif", "image/avif", 50, true, false, 31, "Smallest files (Android 12+)"),
    GIF("GIF", "gif", "image/gif", 100, false, false, 26, "Palette, still frame only"),
    QOI("QOI", "qoi", "image/qoi", 100, false, true, 26, "Fast lossless"),
    ;

    fun isAvailable(): Boolean = Build.VERSION.SDK_INT >= minSdk
}

/** Resize kernels, matching the web worker methods (HQX is pixel-art only and omitted). */
enum class ResizeMethod(val label: String) {
    TRIANGLE("Triangle (bilinear)"),
    CATROM("Catmull-Rom (bicubic)"),
    MITCHELL("Mitchell"),
    LANCZOS3("Lanczos3"),
}

/** All user-facing encode options. Defaults mirror the Squoosh web defaults. */
data class EncodeSettings(
    val format: OutputFormat = OutputFormat.WEBP,
    val quality: Int = 75,
    val lossless: Boolean = false,
    val resizeEnabled: Boolean = false,
    val resizeWidth: Int = 0,
    val resizeHeight: Int = 0,
    val resizeMethod: ResizeMethod = ResizeMethod.LANCZOS3,
    val fitContain: Boolean = false,
    val rotateDeg: Int = 0,
    val quantizeEnabled: Boolean = false,
    val quantizeColors: Int = 256,
    val dither: Boolean = true,
) {
    fun withFormat(f: OutputFormat): EncodeSettings = copy(
        format = f,
        quality = f.defaultQuality,
        lossless = false,
    )
}

data class Preset(val name: String, val settings: EncodeSettings)

val PRESETS: List<Preset> = listOf(
    Preset("Web (WebP 75)", EncodeSettings(OutputFormat.WEBP, 75)),
    Preset("Smallest (WebP 50)", EncodeSettings(OutputFormat.WEBP, 50)),
    Preset("Photo (JPEG 85)", EncodeSettings(OutputFormat.JPEG, 85)),
    Preset("AVIF (50)", EncodeSettings(OutputFormat.AVIF, 50)),
    Preset("Lossless (WebP)", EncodeSettings(OutputFormat.WEBP, 100, lossless = true)),
    Preset("Lossless (PNG)", EncodeSettings(OutputFormat.PNG, 100)),
)

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.US, "%.2f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun savingsPercent(original: Long, compressed: Long): Int {
    if (original <= 0) return 0
    val pct = (1.0 - compressed.toDouble() / original.toDouble()) * 100.0
    return pct.toInt()
}
