package app.squoosh.android

import android.graphics.Bitmap
import android.util.Log
import com.awxkee.jxlcoder.JxlChannelsConfiguration
import com.awxkee.jxlcoder.JxlCoder
import com.awxkee.jxlcoder.JxlCompressionOption
import com.awxkee.jxlcoder.JxlEffort

/**
 * Guarded wrapper around the bundled JPEG XL codec (jxl-coder, MIT/Apache-2.0).
 *
 * Squoosh.app ships JPEG XL as WASM; a native app cannot run that, so the same
 * codec family (libjxl-compatible `jxl-rs`) is compiled into the APK instead.
 * The native library is per-ABI, so every entry point is wrapped: on an exotic
 * device without a matching `.so` the format simply reports as unavailable and
 * the rest of the app keeps working.
 */
object JxlSupport {

    private const val TAG = "JxlSupport"

    /** Loads the native codec once and remembers whether it answered. */
    val available: Boolean by lazy {
        runCatching { JxlCoder.isJXL(ByteArray(0)) }
            .onFailure { Log.w(TAG, "JPEG XL codec unavailable on this ABI", it) }
            .isSuccess
    }

    fun isJxl(bytes: ByteArray): Boolean =
        bytes.size >= 2 && available && runCatching { JxlCoder.isJXL(bytes) }.getOrDefault(false)

    fun dimensions(bytes: ByteArray): Pair<Int, Int>? {
        if (bytes.size < 2 || !available) return null
        return runCatching { JxlCoder.getSize(bytes) }
            .getOrNull()
            ?.let { it.width to it.height }
    }

    /**
     * Decodes [bytes], letting the codec scale down in one pass when the image
     * is larger than [maxSize]. Returns null when the codec is missing or the
     * file is not decodable.
     */
    fun decodeSampled(bytes: ByteArray, maxSize: Int): Bitmap? {
        if (!available) return null
        return runCatching {
            val size = JxlCoder.getSize(bytes)
            val longest = if (size != null) maxOf(size.width, size.height) else 0
            if (size == null || maxSize <= 0 || longest <= maxSize) {
                JxlCoder.decode(bytes)
            } else {
                val scale = maxSize.toFloat() / longest
                JxlCoder.decodeSampled(
                    bytes,
                    (size.width * scale).toInt().coerceAtLeast(1),
                    (size.height * scale).toInt().coerceAtLeast(1),
                )
            }
        }.onFailure { Log.w(TAG, "JPEG XL decode failed", it) }.getOrNull()
    }

    /**
     * Encodes [bitmap] lossily at [quality] (0-100, higher is better) or as a
     * mathematical lossless image. Throws when the codec is unavailable so the
     * caller can surface a normal encode error.
     */
    fun encode(bitmap: Bitmap, quality: Int, lossless: Boolean): ByteArray {
        check(available) { "JPEG XL encoder is not available on this device" }
        return JxlCoder.encode(
            bitmap = bitmap,
            channelsConfiguration = if (bitmap.hasAlpha()) {
                JxlChannelsConfiguration.RGBA
            } else {
                JxlChannelsConfiguration.RGB
            },
            compressionOption = if (lossless) {
                JxlCompressionOption.LOSSLESS
            } else {
                JxlCompressionOption.LOSSY
            },
            effort = JxlEffort.SQUIRREL,
            quality = if (lossless) 100 else quality.coerceIn(1, 100),
        )
    }
}
