package app.squoosh.android

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class PickedImage(
    val id: String,
    val uri: Uri?,
    val name: String,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val inputFormat: String,
    val thumb: Bitmap?,
    val sample: Bitmap? = null,
)

data class ProcessedResult(
    val itemId: String,
    val fileName: String,
    val bytes: ByteArray?,
    val originalBytes: Long,
    val width: Int,
    val height: Int,
    val format: OutputFormat,
    val elapsedMs: Long,
    val error: String? = null,
)

data class UiState(
    val images: List<PickedImage> = emptyList(),
    val selectedId: String? = null,
    val settings: EncodeSettings = EncodeSettings(),
    val editorBitmap: Bitmap? = null,
    val editorLoading: Boolean = false,
    val previewBitmap: Bitmap? = null,
    val result: ProcessedResult? = null,
    val processing: Boolean = false,
    val batchRunning: Boolean = false,
    val batchDone: Int = 0,
    val batchTotal: Int = 0,
    val batchResults: Map<String, ProcessedResult> = emptyMap(),
    val message: String? = null,
)

class SquooshViewModel : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun addUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = ArrayList<PickedImage>()
            for (uri in uris) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                }
                val info = Engine.probe(context, uri)
                val thumb = Engine.decode(context, uri, maxSize = 256)
                val id = UUID.randomUUID().toString()
                added.add(
                    PickedImage(
                        id = id,
                        uri = uri,
                        name = info.name,
                        sizeBytes = info.sizeBytes,
                        width = info.width,
                        height = info.height,
                        inputFormat = info.formatLabel,
                        thumb = thumb,
                    ),
                )
            }
            _state.update { s ->
                val images = s.images + added
                s.copy(
                    images = images,
                    selectedId = s.selectedId ?: added.firstOrNull()?.id,
                    message = "Added ${added.size} image(s)",
                )
            }
            val first = added.firstOrNull()
            if (first != null && _state.value.selectedId == first.id) loadEditor(context, first)
        }
    }

    fun addSample() {
        viewModelScope.launch(Dispatchers.Default) {
            val bmp = makeSampleBitmap()
            val png = Engine.encode(bmp, EncodeSettings(OutputFormat.PNG, 100))
            val id = UUID.randomUUID().toString()
            val item = PickedImage(
                id = id,
                uri = null,
                name = "sample.png",
                sizeBytes = png.size.toLong(),
                width = bmp.width,
                height = bmp.height,
                inputFormat = "PNG",
                thumb = Bitmap.createScaledBitmap(bmp, 256, 192, true),
                sample = bmp,
            )
            _state.update { s ->
                s.copy(
                    images = s.images + item,
                    selectedId = id,
                    editorBitmap = bmp,
                    message = "Sample image added",
                )
            }
        }
    }

    fun select(context: Context, id: String) {
        val item = _state.value.images.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(selectedId = id, result = null, previewBitmap = null) }
        loadEditor(context, item)
    }

    private fun loadEditor(context: Context, item: PickedImage) {
        if (item.sample != null) {
            _state.update { it.copy(editorBitmap = item.sample, editorLoading = false) }
            return
        }
        val uri = item.uri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(editorLoading = true) }
            val bmp = Engine.decode(context, uri)
            _state.update { s ->
                if (s.selectedId != item.id) {
                    bmp?.recycle()
                    s
                } else {
                    val old = s.editorBitmap
                    if (old != null && old !== bmp && old !== item.sample && !old.isRecycled) old.recycle()
                    s.copy(editorBitmap = bmp, editorLoading = false)
                }
            }
        }
    }

    fun updateSettings(settings: EncodeSettings) {
        _state.update { it.copy(settings = settings) }
    }

    fun remove(id: String) {
        _state.update { s ->
            val images = s.images.filterNot { it.id == id }
            val selected = if (s.selectedId == id) images.firstOrNull()?.id else s.selectedId
            s.copy(images = images, selectedId = selected, result = if (selected == null) null else s.result)
        }
    }

    fun clearAll() {
        _state.update { UiState(settings = it.settings) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun processOne(context: Context, item: PickedImage, settings: EncodeSettings): ProcessedResult {
        val start = System.currentTimeMillis()
        return try {
            val src = item.sample ?: Engine.decode(context, item.uri!!)
                ?: return ProcessedResult(item.id, item.name, null, item.sizeBytes, 0, 0, settings.format, 0, "Could not decode image")
            val processed = Engine.applyPipeline(src, settings)
            val bytes = Engine.encode(processed, settings)
            val base = item.name.substringBeforeLast(".")
            val fileName = "$base.${settings.format.extension}"
            ProcessedResult(
                itemId = item.id,
                fileName = fileName,
                bytes = bytes,
                originalBytes = item.sizeBytes,
                width = processed.width,
                height = processed.height,
                format = settings.format,
                elapsedMs = System.currentTimeMillis() - start,
            )
        } catch (e: Exception) {
            ProcessedResult(item.id, item.name, null, item.sizeBytes, 0, 0, settings.format, 0, e.message ?: "Failed")
        }
    }

    fun processSelected(context: Context) {
        val s = _state.value
        val item = s.images.firstOrNull { it.id == s.selectedId } ?: return
        val settings = s.settings
        viewModelScope.launch(Dispatchers.Default) {
            _state.update { it.copy(processing = true, result = null) }
            val result = processOne(context, item, settings)
            var preview: Bitmap? = null
            val resultBytes = result.bytes
            if (resultBytes != null) {
                preview = Engine.decodeBytes(resultBytes)
                if (preview != null && (preview.width > 1600 || preview.height > 1600)) {
                    val scale = 1600f / maxOf(preview.width, preview.height)
                    val scaled = Bitmap.createScaledBitmap(
                        preview,
                        (preview.width * scale).toInt().coerceAtLeast(1),
                        (preview.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                    preview.recycle()
                    preview = scaled
                }
            }
            _state.update {
                it.copy(
                    processing = false,
                    result = result,
                    previewBitmap = preview,
                    message = if (result.error != null) result.error else "Compressed to ${formatBytes(result.bytes!!.size.toLong())}",
                )
            }
        }
    }

    fun processAll(context: Context) {
        val s = _state.value
        if (s.images.isEmpty() || s.batchRunning) return
        val settings = s.settings
        val items = s.images
        viewModelScope.launch(Dispatchers.Default) {
            _state.update {
                it.copy(batchRunning = true, batchDone = 0, batchTotal = items.size, batchResults = emptyMap())
            }
            val done = AtomicInteger(0)
            val semaphore = Semaphore(3)
            val results = items.map { item ->
                async {
                    semaphore.withPermit {
                        val r = processOne(context, item, settings)
                        _state.update { st ->
                            st.copy(
                                batchDone = done.incrementAndGet(),
                                batchResults = st.batchResults + (item.id to r),
                            )
                        }
                        r
                    }
                }
            }.awaitAll()
            _state.update {
                it.copy(
                    batchRunning = false,
                    message = "Processed ${results.count { r -> r.error == null }}/${results.size} images",
                )
            }
        }
    }

    fun saveResult(context: Context) {
        val r = _state.value.result ?: return
        val bytes = r.bytes ?: return
        val ok = Save.saveToGallery(context, bytes, r.fileName, r.format.mime)
        _state.update { it.copy(message = if (ok) "Saved to Pictures/Squoosh" else "Save failed") }
    }

    fun shareResult(context: Context) {
        val r = _state.value.result ?: return
        val bytes = r.bytes ?: return
        Save.shareFile(context, bytes, r.fileName, r.format.mime)
    }

    fun saveAll(context: Context) {
        val results = _state.value.batchResults.values.filter { it.bytes != null }
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var ok = 0
            for (r in results) {
                if (Save.saveToGallery(context, r.bytes!!, r.fileName, r.format.mime)) ok++
            }
            _state.update { it.copy(message = "Saved $ok/${results.size} to Pictures/Squoosh") }
        }
    }

    fun exportZipToUri(context: Context, uri: Uri) {
        val results = _state.value.batchResults.values.filter { it.bytes != null }
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = results.map { it.fileName to it.bytes!! }
            val ok = Save.writeZipToUri(context, uri, items)
            _state.update { it.copy(message = if (ok) "ZIP saved" else "ZIP save failed") }
        }
    }

    fun shareZip(context: Context) {
        val results = _state.value.batchResults.values.filter { it.bytes != null }
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = results.map { it.fileName to it.bytes!! }
            Save.shareZip(context, items, "squoosh-batch.zip")
        }
    }

    companion object {
        /** Deterministic colorful test image (no asset needed). */
        fun makeSampleBitmap(): Bitmap {
            val w = 1200
            val h = 900
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val r = ((x * 255) / w).coerceIn(0, 255)
                    val g = ((y * 255) / h).coerceIn(0, 255)
                    val b = (((x + y) * 255) / (w + h)).coerceIn(0, 255)
                    pixels[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            bmp.setPixels(pixels, 0, w, 0, 0, w, h)
            // Draw a few solid shapes so compression has something to do.
            for (y in 200 until 500) {
                for (x in 200 until 600) {
                    bmp.setPixel(x, y, 0xFFFF0000.toInt())
                }
            }
            for (y in 500 until 750) {
                for (x in 600 until 1000) {
                    bmp.setPixel(x, y, 0xFF00FF00.toInt())
                }
            }
            return bmp
        }
    }
}
