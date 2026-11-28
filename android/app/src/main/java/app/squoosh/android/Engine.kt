package app.squoosh.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class ImageInfo(
    val name: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val formatLabel: String,
)

object Engine {

    // ---------- Probing / decoding ----------

    fun queryName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return c.getString(idx) ?: "image"
            }
        }
        return "image"
    }

    fun querySize(context: Context, uri: Uri): Long {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && !c.isNull(idx)) return c.getLong(idx)
            }
        }
        return 0L
    }

    fun readBytes(context: Context, uri: Uri): ByteArray? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (_: Exception) {
            null
        }
    }

    /** Magic-number sniffing, mirroring the web app's sniffer. */
    fun sniffFormat(bytes: ByteArray): String {
        if (bytes.size < 12) return "Unknown"
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        fun s(from: Int, len: Int) = String(bytes, from, len, Charsets.US_ASCII)
        return when {
            b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47 -> "PNG"
            b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF -> "JPEG"
            s(0, 6) == "GIF87a" || s(0, 6) == "GIF89a" -> "GIF"
            s(0, 4) == "RIFF" && s(8, 4) == "WEBP" -> "WebP"
            s(0, 4) == "qoif" -> "QOI"
            b(0) == 0x42 && b(1) == 0x4D -> "BMP"
            bytes.size >= 12 && s(4, 4) == "ftyp" && (s(8, 4) == "avif" || s(8, 4) == "avis") -> "AVIF"
            b(0) == 0xFF && b(1) == 0x0A -> "JPEG XL"
            b(0) == 0x00 && b(1) == 0x00 && b(2) == 0x00 && b(3) == 0x0C && s(4, 4) == "JXL " -> "JPEG XL"
            b(0) == 0xF4 && b(1) == 0xFF && b(2) == 0x6F -> "WebP v2"
            else -> "Unknown"
        }
    }

    fun probe(context: Context, uri: Uri): ImageInfo {
        val name = queryName(context, uri)
        val size = querySize(context, uri)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
        }
        var w = opts.outWidth
        var h = opts.outHeight
        var format = opts.outMimeType?.substringAfter("/")?.uppercase() ?: "Unknown"
        if (w <= 0 || h <= 0) {
            val bytes = readBytes(context, uri)
            if (bytes != null) {
                format = sniffFormat(bytes)
                val qoi = QoiCodec.dimensions(bytes)
                if (qoi != null) {
                    w = qoi.first
                    h = qoi.second
                } else {
                    JxlSupport.dimensions(bytes)?.let { (jw, jh) ->
                        w = jw
                        h = jh
                    }
                }
            }
        }
        return ImageInfo(name, size, w, h, format)
    }

    fun sampleSizeFor(w: Int, h: Int, maxW: Int, maxH: Int): Int {
        var s = 1
        while (w / (s * 2) >= maxW && h / (s * 2) >= maxH) s *= 2
        return s
    }

    /** Decode with downsampling + EXIF orientation. Falls back to the QOI decoder. */
    fun decode(context: Context, uri: Uri, maxSize: Int = 4096): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (_: Exception) {
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = if (bounds.outWidth > 0) sampleSizeFor(bounds.outWidth, bounds.outHeight, maxSize, maxSize) else 1
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded: Bitmap? = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        } catch (_: Exception) {
            null
        }
        val bitmap = decoded
            ?: run {
                val bytes = readBytes(context, uri) ?: return null
                // JPEG XL is bundled, not platform-provided; QOI is pure Kotlin.
                JxlSupport.decodeSampled(bytes, maxSize) ?: QoiCodec.decode(bytes)
            }
            ?: return null
        return applyExifOrientation(context, uri, bitmap)
    }

    fun decodeBytes(bytes: ByteArray): Bitmap? {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return it }
        JxlSupport.decodeSampled(bytes, Int.MAX_VALUE)?.let { return it }
        return QoiCodec.decode(bytes)
    }

    private fun applyExifOrientation(context: Context, uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        if (orientation == ExifInterface.ORIENTATION_NORMAL) return bitmap
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        return rotated
    }

    // ---------- Pipeline: rotate -> resize -> quantize ----------

    fun applyPipeline(source: Bitmap, settings: EncodeSettings): Bitmap {
        var bmp = source
        if (settings.rotateDeg != 0) bmp = rotate(bmp, settings.rotateDeg)
        if (settings.resizeEnabled) {
            val targetW = settings.targetWidth(bmp.width)
            val targetH = settings.targetHeight(bmp.height)
            if (targetW > 0 && targetH > 0 && (targetW != bmp.width || targetH != bmp.height)) {
                bmp = resize(bmp, targetW, targetH, settings.resizeMethod, settings.fitContain)
            }
        }
        if (settings.quantizeEnabled) {
            bmp = quantize(bmp, settings.quantizeColors.coerceIn(2, 256), settings.dither)
        }
        return bmp
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    fun resize(bitmap: Bitmap, dw: Int, dh: Int, method: ResizeMethod, fitContain: Boolean): Bitmap {
        val sw = bitmap.width
        val sh = bitmap.height
        if (dw == sw && dh == sh) return bitmap
        var sx = 0
        var sy = 0
        var srcW = sw
        var srcH = sh
        if (fitContain) {
            // Center-crop to the destination aspect (web "contain" behaviour).
            val currentAspect = sw.toDouble() / sh
            val endAspect = dw.toDouble() / dh
            if (endAspect > currentAspect) {
                val newSh = (sw / endAspect).toInt()
                sy = (sh - newSh) / 2
                srcH = newSh
            } else {
                val newSw = (sh * endAspect).toInt()
                sx = (sw - newSw) / 2
                srcW = newSw
            }
        }
        val srcPixels = IntArray(srcW * srcH)
        bitmap.getPixels(srcPixels, 0, srcW, sx, sy, srcW, srcH)
        val out = resample(srcPixels, srcW, srcH, dw, dh, method)
        return Bitmap.createBitmap(out, dw, dh, Bitmap.Config.ARGB_8888)
    }

    private fun kernel(method: ResizeMethod, x: Double): Double {
        val ax = abs(x)
        return when (method) {
            ResizeMethod.TRIANGLE -> max(0.0, 1.0 - ax)
            ResizeMethod.CATROM -> catmullRom(ax)
            ResizeMethod.MITCHELL -> mitchell(ax)
            ResizeMethod.LANCZOS3 -> lanczos3(ax)
        }
    }

    private fun baseRadius(method: ResizeMethod): Double = when (method) {
        ResizeMethod.TRIANGLE -> 1.0
        ResizeMethod.CATROM, ResizeMethod.MITCHELL -> 2.0
        ResizeMethod.LANCZOS3 -> 3.0
    }

    private fun catmullRom(x: Double): Double {
        // Catmull-Rom spline (a = -0.5).
        return when {
            x < 1.0 -> 1.5 * x * x * x - 2.5 * x * x + 1.0
            x < 2.0 -> -0.5 * x * x * x + 2.5 * x * x - 4.0 * x + 2.0
            else -> 0.0
        }
    }

    private fun mitchell(x: Double): Double {
        // Mitchell-Netravali (B = C = 1/3).
        return when {
            x < 1.0 -> (7.0 * x * x * x - 12.0 * x * x + 6.0) / 6.0
            x < 2.0 -> (-x * x * x + 6.0 * x * x - 12.0 * x + 8.0) / 6.0
            else -> 0.0
        }
    }

    private fun lanczos3(x: Double): Double {
        if (x >= 3.0) return 0.0
        if (x == 0.0) return 1.0
        val px = Math.PI * x
        return (sin(px) / px) * (sin(px / 3.0) / (px / 3.0))
    }

    private fun sin(v: Double): Double = Math.sin(v)

    /** Separable resampling in premultiplied-alpha space (fast + halo-free). Banded to bound memory. */
    private fun resample(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int, method: ResizeMethod): IntArray {
        val scaleX = max(sw.toDouble() / dw, 1.0)
        val scaleY = max(sh.toDouble() / dh, 1.0)
        val radiusX = baseRadius(method) * scaleX
        val radiusY = baseRadius(method) * scaleY
        val out = IntArray(dw * dh)
        val band = 128
        var y = 0
        while (y < dh) {
            val yEnd = minOf(y + band, dh)
            val srcTop = maxOf(0, floor((y + 0.5) * sh / dh - 0.5 - radiusY).toInt())
            val srcBottom = minOf(sh - 1, ceil((yEnd - 0.5) * sh / dh - 0.5 + radiusY).toInt())
            val bandRows = srcBottom - srcTop + 1
            val tmp = FloatArray(dw * bandRows * 4)
            // Horizontal pass for source rows [srcTop, srcBottom].
            for (sy in srcTop..srcBottom) {
                val rowOff = sy * sw
                val tmpRow = (sy - srcTop) * dw * 4
                for (x in 0 until dw) {
                    val center = (x + 0.5) * sw / dw - 0.5
                    val x0 = maxOf(0, floor(center - radiusX).toInt())
                    val x1 = minOf(sw - 1, ceil(center + radiusX).toInt())
                    var sumW = 0.0
                    var pr = 0.0
                    var pg = 0.0
                    var pb = 0.0
                    var pa = 0.0
                    for (sx in x0..x1) {
                        val wgt = kernel(method, (sx - center) / scaleX)
                        if (wgt == 0.0) continue
                        val px = src[rowOff + sx]
                        val a = ((px ushr 24) and 0xFF) / 255.0
                        pr += ((px ushr 16) and 0xFF) * a * wgt
                        pg += ((px ushr 8) and 0xFF) * a * wgt
                        pb += (px and 0xFF) * a * wgt
                        pa += a * wgt
                        sumW += wgt
                    }
                    val inv = if (sumW != 0.0) 1.0 / sumW else 0.0
                    val o = tmpRow + x * 4
                    tmp[o] = (pr * inv).toFloat()
                    tmp[o + 1] = (pg * inv).toFloat()
                    tmp[o + 2] = (pb * inv).toFloat()
                    tmp[o + 3] = (pa * inv * 255.0).toFloat()
                }
            }
            // Vertical pass for dest rows [y, yEnd).
            for (dy in y until yEnd) {
                val center = (dy + 0.5) * sh / dh - 0.5
                val y0 = maxOf(0, floor(center - radiusY).toInt())
                val y1 = minOf(sh - 1, ceil(center + radiusY).toInt())
                for (x in 0 until dw) {
                    var sumW = 0.0
                    var pr = 0.0
                    var pg = 0.0
                    var pb = 0.0
                    var pa = 0.0
                    for (sy in y0..y1) {
                        val wgt = kernel(method, (sy - center) / scaleY)
                        if (wgt == 0.0) continue
                        val o = ((sy - srcTop) * dw + x) * 4
                        pr += tmp[o] * wgt
                        pg += tmp[o + 1] * wgt
                        pb += tmp[o + 2] * wgt
                        pa += tmp[o + 3] * wgt
                        sumW += wgt
                    }
                    val inv = if (sumW != 0.0) 1.0 / sumW else 0.0
                    val a255 = (pa * inv).coerceIn(0.0, 255.0)
                    val a = a255 / 255.0
                    val r = if (a > 0.0) (pr * inv / a).roundToInt().coerceIn(0, 255) else 0
                    val g = if (a > 0.0) (pg * inv / a).roundToInt().coerceIn(0, 255) else 0
                    val b = if (a > 0.0) (pb * inv / a).roundToInt().coerceIn(0, 255) else 0
                    out[dy * dw + x] = (a255.roundToInt() shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            y = yEnd
        }
        return out
    }

    // ---------- Quantize (median-cut + optional Floyd-Steinberg) ----------

    fun quantize(bitmap: Bitmap, maxColors: Int, dither: Boolean): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val palette = medianCutPalette(pixels, maxColors)
        if (palette.isEmpty()) return bitmap
        if (!dither) {
            val cache = HashMap<Int, Int>(palette.size * 4)
            for (i in pixels.indices) {
                val px = pixels[i]
                val rgb = px and 0xFFFFFF
                val idx = cache.getOrPut(rgb) { nearestPaletteIndex(rgb, palette) }
                pixels[i] = (px and 0xFF000000.toInt()) or palette[idx]
            }
        } else {
            // Floyd-Steinberg with two row buffers (bounded memory).
            var cur = FloatArray(w * 3)
            var next = FloatArray(w * 3)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val px = pixels[y * w + x]
                    val o = x * 3
                    cur[o] += ((px ushr 16) and 0xFF)
                    cur[o + 1] += ((px ushr 8) and 0xFF)
                    cur[o + 2] += (px and 0xFF)
                }
                for (x in 0 until w) {
                    val i = y * w + x
                    val o = x * 3
                    val r = cur[o].roundToInt().coerceIn(0, 255)
                    val g = cur[o + 1].roundToInt().coerceIn(0, 255)
                    val b = cur[o + 2].roundToInt().coerceIn(0, 255)
                    val rgb = (r shl 16) or (g shl 8) or b
                    val c = palette[nearestPaletteIndex(rgb, palette)]
                    pixels[i] = (pixels[i] and 0xFF000000.toInt()) or c
                    val er = cur[o] - ((c ushr 16) and 0xFF)
                    val eg = cur[o + 1] - ((c ushr 8) and 0xFF)
                    val eb = cur[o + 2] - (c and 0xFF)
                    if (x + 1 < w) {
                        val n = (x + 1) * 3
                        cur[n] += er * 7f / 16f
                        cur[n + 1] += eg * 7f / 16f
                        cur[n + 2] += eb * 7f / 16f
                    }
                    if (x - 1 >= 0) {
                        val n = (x - 1) * 3
                        next[n] += er * 3f / 16f
                        next[n + 1] += eg * 3f / 16f
                        next[n + 2] += eb * 3f / 16f
                    }
                    next[o] += er * 5f / 16f
                    next[o + 1] += eg * 5f / 16f
                    next[o + 2] += eb * 5f / 16f
                    if (x + 1 < w) {
                        val n = (x + 1) * 3
                        next[n] += er * 1f / 16f
                        next[n + 1] += eg * 1f / 16f
                        next[n + 2] += eb * 1f / 16f
                    }
                }
                val tmp = cur
                cur = next
                next = tmp
                next.fill(0f)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    // ---------- Encoding ----------

    fun encode(bitmap: Bitmap, settings: EncodeSettings): ByteArray {
        val out = ByteArrayOutputStream()
        val ok = when (settings.format) {
            OutputFormat.JPEG -> bitmap.compress(Bitmap.CompressFormat.JPEG, settings.quality.coerceIn(0, 100), out)
            OutputFormat.PNG -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            OutputFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    if (settings.lossless) {
                        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSLESS, 100, out)
                    } else {
                        bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, settings.quality.coerceIn(0, 100), out)
                    }
                } else {
                    @Suppress("DEPRECATION")
                    bitmap.compress(Bitmap.CompressFormat.WEBP, settings.quality.coerceIn(0, 100), out)
                }
            }
            OutputFormat.AVIF -> {
                // AVIF encoding is not part of the public CompressFormat API on
                // every release, so resolve it at runtime when the device has it.
                val fmt = runCatching { Bitmap.CompressFormat.valueOf("AVIF") }.getOrNull()
                    ?: throw IllegalStateException("This device has no AVIF encoder — try WebP or JPEG")
                bitmap.compress(fmt, settings.quality.coerceIn(0, 100), out)
            }
            OutputFormat.GIF -> {
                out.write(GifEncoder.encode(bitmap))
                true
            }
            OutputFormat.QOI -> {
                out.write(QoiCodec.encode(bitmap))
                true
            }
            OutputFormat.JXL -> {
                out.write(JxlSupport.encode(bitmap, settings.quality, settings.lossless))
                true
            }
        }
        if (!ok) throw IllegalStateException("Encoding failed")
        return out.toByteArray()
    }
}

/** Median-cut palette (RGB). Shared by quantize + GIF. */
fun medianCutPalette(pixels: IntArray, maxColors: Int): List<Int> {
    if (pixels.isEmpty()) return emptyList()
    val distinct = HashSet<Int>()
    val step = maxOf(1, pixels.size / 50000)
    var i = 0
    while (i < pixels.size) {
        distinct.add(pixels[i] and 0xFFFFFF)
        i += step
    }
    if (distinct.size <= maxColors) return distinct.toList()
    var boxes: List<List<Int>> = listOf(distinct.toList())
    while (boxes.size < maxColors) {
        var bestIdx = -1
        var bestRange = -1
        var bestChannel = 0
        for ((bi, box) in boxes.withIndex()) {
            if (box.size < 2) continue
            var rMin = 255; var rMax = 0
            var gMin = 255; var gMax = 0
            var bMin = 255; var bMax = 0
            for (c in box) {
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                if (r < rMin) rMin = r
                if (r > rMax) rMax = r
                if (g < gMin) gMin = g
                if (g > gMax) gMax = g
                if (b < bMin) bMin = b
                if (b > bMax) bMax = b
            }
            val ranges = intArrayOf(rMax - rMin, gMax - gMin, bMax - bMin)
            val ch = ranges.indices.maxByOrNull { ranges[it] } ?: 0
            if (ranges[ch] > bestRange) {
                bestRange = ranges[ch]
                bestIdx = bi
                bestChannel = ch
            }
        }
        if (bestIdx < 0) break
        val box = boxes[bestIdx]
        val sorted = box.sortedBy {
            when (bestChannel) {
                0 -> (it ushr 16) and 0xFF
                1 -> (it ushr 8) and 0xFF
                else -> it and 0xFF
            }
        }
        val mid = sorted.size / 2
        val next = ArrayList<List<Int>>(boxes.size + 1)
        for ((bi, b) in boxes.withIndex()) {
            if (bi == bestIdx) {
                next.add(sorted.subList(0, mid))
                next.add(sorted.subList(mid, sorted.size))
            } else {
                next.add(b)
            }
        }
        boxes = next
    }
    return boxes.map { box ->
        var r = 0L; var g = 0L; var b = 0L
        for (c in box) {
            r += (c ushr 16) and 0xFF
            g += (c ushr 8) and 0xFF
            b += c and 0xFF
        }
        val n = box.size.toLong()
        ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
}

fun nearestPaletteIndex(rgb: Int, palette: List<Int>): Int {
    val r = (rgb ushr 16) and 0xFF
    val g = (rgb ushr 8) and 0xFF
    val b = rgb and 0xFF
    var best = 0
    var bestDist = Int.MAX_VALUE
    for ((i, c) in palette.withIndex()) {
        val dr = r - ((c ushr 16) and 0xFF)
        val dg = g - ((c ushr 8) and 0xFF)
        val db = b - (c and 0xFF)
        val d = dr * dr + dg * dg + db * db
        if (d < bestDist) {
            bestDist = d
            best = i
        }
    }
    return best
}
