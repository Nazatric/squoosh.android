package app.squoosh.android

import android.graphics.Bitmap

/**
 * Pure-Kotlin QOI codec (https://qoi.rs/) and a minimal GIF89a encoder.
 * Android has no platform GIF encoder, so GIF output is implemented here.
 * Both are lossless except for GIF palette reduction (handled by the caller).
 */
object QoiCodec {

    fun isQoi(bytes: ByteArray): Boolean =
        bytes.size >= 14 &&
            bytes[0] == 'q'.code.toByte() && bytes[1] == 'o'.code.toByte() &&
            bytes[2] == 'i'.code.toByte() && bytes[3] == 'f'.code.toByte()

    fun encode(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = java.io.ByteArrayOutputStream(14 + pixels.size * 4 + 8)
        out.write('q'.code)
        out.write('o'.code)
        out.write('i'.code)
        out.write('f'.code)
        out.write((w ushr 24) and 0xFF)
        out.write((w ushr 16) and 0xFF)
        out.write((w ushr 8) and 0xFF)
        out.write(w and 0xFF)
        out.write((h ushr 24) and 0xFF)
        out.write((h ushr 16) and 0xFF)
        out.write((h ushr 8) and 0xFF)
        out.write(h and 0xFF)
        val hasAlpha = pixels.any { (it ushr 24) != 0xFF }
        out.write(if (hasAlpha) 4 else 3)
        out.write(0) // sRGB
        val index = IntArray(64)
        var prev = 0xFF000000.toInt()
        var run = 0
        fun flushRun() {
            if (run > 0) {
                out.write(0xC0 or (run - 1))
                run = 0
            }
        }
        for (px in pixels) {
            if (px == prev) {
                run++
                if (run == 62) flushRun()
            } else {
                flushRun()
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val a = (px ushr 24) and 0xFF
                val hash = (r * 3 + g * 5 + b * 7 + a * 11) % 64
                if (index[hash] == px) {
                    out.write(hash)
                } else {
                    index[hash] = px
                    val pr = (prev ushr 16) and 0xFF
                    val pg = (prev ushr 8) and 0xFF
                    val pb = prev and 0xFF
                    val pa = (prev ushr 24) and 0xFF
                    if (a == pa) {
                        val dr = r - pr
                        val dg = g - pg
                        val db = b - pb
                        if (dr in -2..1 && dg in -2..1 && db in -2..1) {
                            out.write(0x40 or ((dr + 2) shl 4) or ((dg + 2) shl 2) or (db + 2))
                        } else if (dg in -32..31 && (dr - dg) in -8..7 && (db - dg) in -8..7) {
                            out.write(0x80 or (dg + 32))
                            out.write(((dr - dg + 8) shl 4) or (db - dg + 8))
                        } else {
                            out.write(0xFE)
                            out.write(r)
                            out.write(g)
                            out.write(b)
                        }
                    } else {
                        out.write(0xFF)
                        out.write(r)
                        out.write(g)
                        out.write(b)
                        out.write(a)
                    }
                }
            }
            prev = px
        }
        flushRun()
        repeat(7) { out.write(0) }
        out.write(1)
        return out.toByteArray()
    }

    fun decode(bytes: ByteArray): Bitmap? {
        if (!isQoi(bytes)) return null
        var pos = 4
        fun u32(): Int {
            val v = ((bytes[pos].toInt() and 0xFF) shl 24) or
                ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                (bytes[pos + 3].toInt() and 0xFF)
            pos += 4
            return v
        }
        val w = u32()
        val h = u32()
        if (w <= 0 || h <= 0 || w > 30000 || h > 30000) return null
        pos += 2 // channels + colorspace
        val pixels = IntArray(w * h)
        val index = IntArray(64)
        var prev = 0xFF000000.toInt()
        var run = 0
        var i = 0
        while (i < pixels.size && pos < bytes.size - 8) {
            if (run > 0) {
                run--
            } else {
                val b1 = bytes[pos].toInt() and 0xFF
                pos++
                when {
                    b1 == 0xFE -> {
                        val r = bytes[pos].toInt() and 0xFF
                        val g = bytes[pos + 1].toInt() and 0xFF
                        val b = bytes[pos + 2].toInt() and 0xFF
                        pos += 3
                        prev = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                        index[(r * 3 + g * 5 + b * 7 + 255 * 11) % 64] = prev
                    }
                    b1 == 0xFF -> {
                        val r = bytes[pos].toInt() and 0xFF
                        val g = bytes[pos + 1].toInt() and 0xFF
                        val b = bytes[pos + 2].toInt() and 0xFF
                        val a = bytes[pos + 3].toInt() and 0xFF
                        pos += 4
                        prev = (a shl 24) or (r shl 16) or (g shl 8) or b
                        index[(r * 3 + g * 5 + b * 7 + a * 11) % 64] = prev
                    }
                    (b1 and 0xC0) == 0x00 -> {
                        prev = index[b1 and 0x3F]
                    }
                    (b1 and 0xC0) == 0x40 -> {
                        val dr = ((b1 shr 4) and 0x03) - 2
                        val dg = ((b1 shr 2) and 0x03) - 2
                        val db = (b1 and 0x03) - 2
                        val r = ((prev ushr 16) and 0xFF) + dr
                        val g = ((prev ushr 8) and 0xFF) + dg
                        val b = (prev and 0xFF) + db
                        val a = (prev ushr 24) and 0xFF
                        prev = (a shl 24) or (r shl 16) or (g shl 8) or b
                        index[(r * 3 + g * 5 + b * 7 + a * 11) % 64] = prev
                    }
                    (b1 and 0xC0) == 0x80 -> {
                        val b2 = bytes[pos].toInt() and 0xFF
                        pos++
                        val dg = (b1 and 0x3F) - 32
                        val dr = dg + ((b2 shr 4) - 8)
                        val db = dg + ((b2 and 0x0F) - 8)
                        val r = ((prev ushr 16) and 0xFF) + dr
                        val g = ((prev ushr 8) and 0xFF) + dg
                        val b = (prev and 0xFF) + db
                        val a = (prev ushr 24) and 0xFF
                        prev = (a shl 24) or (r shl 16) or (g shl 8) or b
                        index[(r * 3 + g * 5 + b * 7 + a * 11) % 64] = prev
                    }
                    else -> {
                        run = b1 and 0x3F
                    }
                }
            }
            pixels[i] = prev
            i++
        }
        if (i < pixels.size) return null
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Width/height from the QOI header without decoding. */
    fun dimensions(bytes: ByteArray): Pair<Int, Int>? {
        if (!isQoi(bytes) || bytes.size < 12) return null
        val w = ((bytes[4].toInt() and 0xFF) shl 24) or ((bytes[5].toInt() and 0xFF) shl 16) or
            ((bytes[6].toInt() and 0xFF) shl 8) or (bytes[7].toInt() and 0xFF)
        val h = ((bytes[8].toInt() and 0xFF) shl 24) or ((bytes[9].toInt() and 0xFF) shl 16) or
            ((bytes[10].toInt() and 0xFF) shl 8) or (bytes[11].toInt() and 0xFF)
        return if (w > 0 && h > 0) w to h else null
    }
}

/** Minimal single-frame GIF89a encoder (LZW). Alpha is flattened onto white. */
object GifEncoder {

    fun encode(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        // Flatten alpha onto white.
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = (px ushr 24) and 0xFF
            if (a != 0xFF) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val fr = (r * a + 255 * (255 - a)) / 255
                val fg = (g * a + 255 * (255 - a)) / 255
                val fb = (b * a + 255 * (255 - a)) / 255
                pixels[i] = (0xFF shl 24) or (fr shl 16) or (fg shl 8) or fb
            }
        }
        val palette = medianCutPalette(pixels, 256)
        val tableSize = nextPowerOfTwo(palette.size.coerceAtLeast(2))
        val sizeCode = log2Int(tableSize) - 1
        val indices = ByteArray(pixels.size)
        val cache = HashMap<Int, Int>(palette.size * 2)
        for (i in pixels.indices) {
            val rgb = pixels[i] and 0xFFFFFF
            val idx = cache.getOrPut(rgb) { nearestPaletteIndex(rgb, palette) }
            indices[i] = idx.toByte()
        }
        val minCodeSize = maxOf(2, log2Int(tableSize))
        val compressed = lzwCompress(indices, minCodeSize)

        val out = java.io.ByteArrayOutputStream()
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeLE16(out, w)
        writeLE16(out, h)
        out.write(0x80 or 0x70 or sizeCode) // GCT present, 8-bit color res
        out.write(0) // background index
        out.write(0) // pixel aspect
        for (i in 0 until tableSize) {
            val c = if (i < palette.size) palette[i] else 0
            out.write((c ushr 16) and 0xFF)
            out.write((c ushr 8) and 0xFF)
            out.write(c and 0xFF)
        }
        out.write(0x2C) // image descriptor
        writeLE16(out, 0)
        writeLE16(out, 0)
        writeLE16(out, w)
        writeLE16(out, h)
        out.write(0)
        out.write(minCodeSize)
        var p = 0
        while (p < compressed.size) {
            val n = minOf(255, compressed.size - p)
            out.write(n)
            out.write(compressed, p, n)
            p += n
        }
        out.write(0)
        out.write(0x3B)
        return out.toByteArray()
    }

    private fun writeLE16(out: java.io.ByteArrayOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    private fun nextPowerOfTwo(v: Int): Int {
        var p = 1
        while (p < v) p = p shl 1
        return p
    }

    private fun log2Int(v: Int): Int {
        var r = 0
        var x = v
        while (x > 1) {
            x = x shr 1
            r++
        }
        return r
    }

    private fun lzwCompress(indices: ByteArray, minCodeSize: Int): ByteArray {
        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var codeSize = minCodeSize + 1
        var nextCode = eoiCode + 1
        val dict = HashMap<Long, Int>(4096)
        val out = java.io.ByteArrayOutputStream(indices.size)
        var bitBuffer = 0
        var bitCount = 0
        fun emit(code: Int) {
            bitBuffer = bitBuffer or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                out.write(bitBuffer and 0xFF)
                bitBuffer = bitBuffer ushr 8
                bitCount -= 8
            }
        }
        fun reset() {
            dict.clear()
            codeSize = minCodeSize + 1
            nextCode = eoiCode + 1
        }
        reset()
        emit(clearCode)
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val k = indices[i].toInt() and 0xFF
            val key = (prefix.toLong() shl 8) or k.toLong()
            val existing = dict[key]
            if (existing != null) {
                prefix = existing
            } else {
                emit(prefix)
                if (nextCode < 4096) {
                    dict[key] = nextCode
                    nextCode++
                    if (nextCode > (1 shl codeSize) - 1 && codeSize < 12) codeSize++
                } else {
                    emit(clearCode)
                    reset()
                }
                prefix = k
            }
        }
        emit(prefix)
        emit(eoiCode)
        if (bitCount > 0) out.write(bitBuffer and 0xFF)
        return out.toByteArray()
    }
}
