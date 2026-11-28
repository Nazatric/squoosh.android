package app.squoosh.android

import android.os.Build
import java.util.Locale

/**
 * Output formats. Mirrors the web encoders:
 * MozJPEG -> JPEG, OxiPNG -> PNG, WebP, AVIF, JPEG XL, Browser GIF -> GIF, QOI.
 *
 * JPEG XL has no platform codec, so it is bundled natively (see [JxlSupport]);
 * WebP v2 only ever shipped as WASM and has no native implementation, so it is
 * the one format that is honestly absent.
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
    JPEG("JPEG", "jpg", "image/jpeg", 75, true, false, 26, "Universal photo format"),
    PNG("PNG", "png", "image/png", 100, false, true, 26, "Lossless, keeps transparency"),
    WEBP("WebP", "webp", "image/webp", 75, true, true, 26, "Best size for quality"),
    AVIF("AVIF", "avif", "image/avif", 50, true, false, 31, "Smallest files"),
    JXL("JPEG XL", "jxl", "image/jxl", 80, true, true, 26, "Best quality per byte"),
    GIF("GIF", "gif", "image/gif", 100, false, false, 26, "256 colours, still frame"),
    QOI("QOI", "qoi", "image/qoi", 100, false, true, 26, "Fast lossless format"),
    ;

    /**
     * True when this build can actually produce the format on this device.
     * JXL is bundled, but the native library is per-ABI and is probed once.
     */
    fun isAvailable(): Boolean = when (this) {
        JXL -> Build.VERSION.SDK_INT >= minSdk && JxlSupport.available
        else -> Build.VERSION.SDK_INT >= minSdk
    }

    /** Why a format is greyed out, or null when it is ready to use. */
    fun unavailableReason(): String? = when {
        isAvailable() -> null
        this == JXL -> "Not supported by this device's CPU"
        else -> "Needs Android ${minSdk}+"
    }
}

/** Resize kernels, matching the web worker methods (HQX is pixel-art only and omitted). */
enum class ResizeMethod(val label: String) {
    TRIANGLE("Triangle"),
    CATROM("Catmull"),
    MITCHELL("Mitchell"),
    LANCZOS3("Lanczos"),
}

/** All user-facing encode options. Defaults mirror the Squoosh web defaults. */
data class EncodeSettings(
    val format: OutputFormat = OutputFormat.WEBP,
    val quality: Int = 75,
    val lossless: Boolean = false,
    val resizeEnabled: Boolean = false,
    /** Resize by percentage (default) or by absolute pixels. */
    val resizeByPercent: Boolean = true,
    val resizePercent: Int = 50,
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

    /** Target width for a given source, honouring percent vs exact mode. */
    fun targetWidth(sourceWidth: Int): Int = when {
        !resizeEnabled -> sourceWidth
        resizeByPercent -> (sourceWidth * resizePercent / 100).coerceAtLeast(1)
        else -> resizeWidth.coerceAtLeast(1)
    }

    fun targetHeight(sourceHeight: Int): Int = when {
        !resizeEnabled -> sourceHeight
        resizeByPercent -> (sourceHeight * resizePercent / 100).coerceAtLeast(1)
        else -> resizeHeight.coerceAtLeast(1)
    }

    val resizeSummary: String?
        get() = when {
            !resizeEnabled -> null
            resizeByPercent -> "$resizePercent%"
            resizeWidth > 0 -> "${resizeWidth}px wide"
            else -> null
        }
}

data class Preset(val name: String, val settings: EncodeSettings)

val PRESETS: List<Preset> = listOf(
    Preset("Web", EncodeSettings(OutputFormat.WEBP, 75)),
    Preset("Smallest", EncodeSettings(OutputFormat.WEBP, 50)),
    Preset("Photo", EncodeSettings(OutputFormat.JPEG, 85)),
    Preset("AVIF", EncodeSettings(OutputFormat.AVIF, 50)),
    Preset("JXL", EncodeSettings(OutputFormat.JXL, 80)),
    Preset("Lossless", EncodeSettings(OutputFormat.WEBP, 100, lossless = true)),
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
