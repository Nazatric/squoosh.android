package app.squoosh.android

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import kotlin.math.roundToInt

enum class Screen { HOME, EDITOR }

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
    val screen: Screen = Screen.HOME,
    val settings: EncodeSettings = EncodeSettings(),
    val editorBitmap: Bitmap? = null,
    val editorLoading: Boolean = false,
    val previewBitmap: Bitmap? = null,
    val previewForId: String? = null,
    val results: Map<String, ProcessedResult> = emptyMap(),
    val processing: Boolean = false,
    val batchRunning: Boolean = false,
    val batchDone: Int = 0,
    val batchTotal: Int = 0,
    val message: String? = null,
) {
    val selected: PickedImage? get() = images.firstOrNull { it.id == selectedId }
    val selectedResult: ProcessedResult? get() = selectedId?.let { results[it] }
    val totalOriginalBytes: Long get() = images.sumOf { it.sizeBytes }
    val completedResults: List<ProcessedResult>
        get() = results.values.filter { it.bytes != null }
    val totalCompressedBytes: Long
        get() = completedResults.sumOf { it.bytes?.size?.toLong() ?: 0L }
}

class SquooshViewModel : ViewModel() {

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    // ------------------------------------------------------------ adding images

    fun addUris(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val added = ArrayList<PickedImage>()
            for (uri in uris) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (_: Exception) {
                    // Not all providers grant persistable access; the URI still
                    // works for this session.
                }
                val info = Engine.probe(context, uri)
                val thumb = Engine.decode(context, uri, maxSize = 640)
                added.add(
                    PickedImage(
                        id = UUID.randomUUID().toString(),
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
            if (added.isEmpty()) return@launch
            var openFirst = false
            _state.update { s ->
                val images = s.images + added
                openFirst = s.images.isEmpty() && added.size == 1
                s.copy(
                    images = images,
                    selectedId = s.selectedId ?: added.first().id,
                    screen = if (openFirst) Screen.EDITOR else s.screen,
                    message = if (added.size == 1) "Image added" else "${added.size} images added",
                )
            }
            val target = added.first()
            if (openFirst) openEditor(context, target.id)
        }
    }

    /** Adds the three sample images that ship with the Squoosh web app. */
    fun addSamples(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = ArrayList<PickedImage>()
            for (sample in SAMPLE_ASSETS) {
                val bytes = try {
                    context.assets.open(sample.file).use { it.readBytes() }
                } catch (_: Exception) {
                    null
                } ?: continue
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                val thumbW = 720
                val thumbH = (thumbW.toFloat() * bmp.height / bmp.width).roundToInt().coerceAtLeast(1)
                added.add(
                    PickedImage(
                        id = UUID.randomUUID().toString(),
                        uri = null,
                        name = sample.name,
                        sizeBytes = bytes.size.toLong(),
                        width = bmp.width,
                        height = bmp.height,
                        inputFormat = if (sample.file.endsWith(".png")) "PNG" else "JPEG",
                        thumb = Bitmap.createScaledBitmap(bmp, thumbW, thumbH, true),
                        sample = bmp,
                    ),
                )
            }
            if (added.isEmpty()) {
                _state.update { it.copy(message = "Sample images unavailable") }
                return@launch
            }
            _state.update { s ->
                s.copy(
                    images = s.images + added,
                    selectedId = s.selectedId ?: added.first().id,
                    message = "${added.size} sample images added",
                )
            }
        }
    }

    // ------------------------------------------------------------ navigation

    fun openEditor(context: Context, id: String) {
        val item = _state.value.images.firstOrNull { it.id == id } ?: return
        _state.update {
            it.copy(
                selectedId = id,
                screen = Screen.EDITOR,
                editorBitmap = null,
                editorLoading = true,
                previewBitmap = null,
                previewForId = null,
            )
        }
        loadEditor(context, item)
        loadPreviewFor(item)
    }

    fun closeEditor() {
        _state.update { it.copy(screen = Screen.HOME) }
    }

    fun showNext(context: Context) = stepSelection(context, 1)

    fun showPrevious(context: Context) = stepSelection(context, -1)

    private fun stepSelection(context: Context, delta: Int) {
        val s = _state.value
        if (s.images.size < 2) return
        val index = s.images.indexOfFirst { it.id == s.selectedId }
        if (index < 0) return
        val next = s.images[(index + delta + s.images.size) % s.images.size]
        openEditor(context, next.id)
    }

    // ------------------------------------------------------------ settings

    private var startupDefaultsApplied = false

    /**
     * Seeds the encode settings from the saved app defaults. Runs once per
     * process when the app opens, and again (with [force]) when the user asks
     * the settings screen to apply the defaults right away.
     */
    fun applyDefaults(defaults: EncodeSettings, force: Boolean = false) {
        if (startupDefaultsApplied && !force) return
        startupDefaultsApplied = true
        _state.update { s ->
            if (force) {
                s.copy(
                    settings = defaults,
                    results = emptyMap(),
                    previewBitmap = null,
                    previewForId = null,
                )
            } else {
                s.copy(settings = defaults)
            }
        }
    }

    fun updateSettings(settings: EncodeSettings) {
        _state.update { s ->
            // A changed setting means the stored result no longer describes what
            // the selected image would produce, so drop just that one.
            val id = s.selectedId
            s.copy(
                settings = settings,
                results = if (id != null && s.results.containsKey(id)) s.results - id else s.results,
                previewBitmap = if (id != null && s.previewForId == id) null else s.previewBitmap,
                previewForId = if (id != null && s.previewForId == id) null else s.previewForId,
            )
        }
    }

    // ------------------------------------------------------------ editing the set

    fun remove(id: String) {
        _state.update { s ->
            val images = s.images.filterNot { it.id == id }
            val selectedId = when {
                s.selectedId != id -> s.selectedId
                else -> images.firstOrNull()?.id
            }
            s.copy(
                images = images,
                selectedId = selectedId,
                results = s.results - id,
                screen = if (selectedId == null) Screen.HOME else s.screen,
                editorBitmap = if (s.selectedId == id) null else s.editorBitmap,
            )
        }
    }

    fun clearAll() {
        _state.update { UiState(settings = it.settings) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    /** Surfaces a one-off confirmation in the current screen's snackbar. */
    fun showMessage(text: String) {
        _state.update { it.copy(message = text) }
    }

    // ------------------------------------------------------------ compressing

    fun processSelected(context: Context) {
        val s = _state.value
        val item = s.selected ?: return
        if (s.processing) return
        val settings = s.settings
        viewModelScope.launch(Dispatchers.Default) {
            _state.update { it.copy(processing = true) }
            val result = processOne(context, item, settings)
            val preview = result.bytes?.let { decodePreview(it) }
            _state.update { st ->
                st.copy(
                    processing = false,
                    results = st.results + (item.id to result),
                    previewBitmap = preview,
                    previewForId = if (preview != null) item.id else null,
                    message = result.error
                        ?: result.bytes?.let { "Done · ${formatBytes(it.size.toLong())}" },
                )
            }
        }
    }

    fun processAll(context: Context) {
        val s = _state.value
        if (s.images.isEmpty() || s.batchRunning) return
        val items = s.images
        val settings = s.settings
        viewModelScope.launch(Dispatchers.Default) {
            _state.update {
                it.copy(batchRunning = true, batchDone = 0, batchTotal = items.size)
            }
            val semaphore = Semaphore(3)
            val results = items.map { item ->
                async {
                    semaphore.withPermit {
                        val r = processOne(context, item, settings)
                        _state.update { st ->
                            st.copy(
                                batchDone = st.batchDone + 1,
                                results = st.results + (item.id to r),
                            )
                        }
                        r
                    }
                }
            }.awaitAll()
            val selectedId = _state.value.selectedId
            val preview = results.firstOrNull { it.itemId == selectedId }?.bytes?.let { decodePreview(it) }
            _state.update {
                it.copy(
                    batchRunning = false,
                    previewBitmap = preview ?: it.previewBitmap,
                    previewForId = if (preview != null) selectedId else it.previewForId,
                    message = "Compressed ${results.count { r -> r.error == null }} of ${results.size}",
                )
            }
        }
    }

    private suspend fun processOne(
        context: Context,
        item: PickedImage,
        settings: EncodeSettings,
    ): ProcessedResult {
        val start = System.currentTimeMillis()
        return try {
            val src = item.sample ?: Engine.decode(context, item.uri!!)
            ?: return ProcessedResult(
                itemId = item.id,
                fileName = item.name,
                bytes = null,
                originalBytes = item.sizeBytes,
                width = 0,
                height = 0,
                format = settings.format,
                elapsedMs = 0,
                error = "Could not open this image",
            )
            val processed = Engine.applyPipeline(src, settings)
            val bytes = Engine.encode(processed, settings)
            val base = item.name.substringBeforeLast('.').ifBlank { "image" }
            ProcessedResult(
                itemId = item.id,
                fileName = "$base.${settings.format.extension}",
                bytes = bytes,
                originalBytes = item.sizeBytes,
                width = processed.width,
                height = processed.height,
                format = settings.format,
                elapsedMs = System.currentTimeMillis() - start,
            )
        } catch (e: Exception) {
            ProcessedResult(
                itemId = item.id,
                fileName = item.name,
                bytes = null,
                originalBytes = item.sizeBytes,
                width = 0,
                height = 0,
                format = settings.format,
                elapsedMs = 0,
                error = e.message ?: "Compression failed",
            )
        }
    }

    // ------------------------------------------------------------ saving

    fun saveSelected(context: Context) {
        val r = _state.value.selectedResult ?: return
        val bytes = r.bytes ?: return
        val ok = Save.saveToGallery(context, bytes, r.fileName, r.format.mime)
        _state.update {
            it.copy(message = if (ok) "Saved to Pictures/Squoosh" else "Could not save")
        }
    }

    fun shareSelected(context: Context) {
        val r = _state.value.selectedResult ?: return
        val bytes = r.bytes ?: return
        Save.shareFile(context, bytes, r.fileName, r.format.mime)
    }

    fun saveAll(context: Context) {
        val results = _state.value.completedResults
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var ok = 0
            for (r in results) {
                if (Save.saveToGallery(context, r.bytes!!, r.fileName, r.format.mime)) ok++
            }
            _state.update {
                it.copy(message = "Saved $ok of ${results.size} to Pictures/Squoosh")
            }
        }
    }

    fun exportZipToUri(context: Context, uri: Uri) {
        val results = _state.value.completedResults
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = results.map { it.fileName to it.bytes!! }
            val ok = Save.writeZipToUri(context, uri, items)
            _state.update { it.copy(message = if (ok) "ZIP saved" else "Could not save ZIP") }
        }
    }

    fun shareZip(context: Context) {
        val results = _state.value.completedResults
        if (results.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val items = results.map { it.fileName to it.bytes!! }
            Save.shareZip(context, items, "squoosh-batch.zip")
        }
    }

    // ------------------------------------------------------------ previews

    private fun loadEditor(context: Context, item: PickedImage) {
        val existing = item.sample
        if (existing != null) {
            _state.update { it.copy(editorBitmap = existing, editorLoading = false) }
            return
        }
        val uri = item.uri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = Engine.decode(context, uri, maxSize = 2048)
            _state.update { s ->
                if (s.selectedId != item.id) {
                    s
                } else {
                    s.copy(editorBitmap = bmp, editorLoading = false)
                }
            }
        }
    }

    /** Rebuilds the compressed preview for whichever image is selected. */
    private fun loadPreviewFor(item: PickedImage) {
        val result = _state.value.results[item.id] ?: return
        val bytes = result.bytes ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val preview = decodePreview(bytes)
            _state.update { s ->
                if (s.selectedId != item.id) {
                    s
                } else {
                    s.copy(
                        previewBitmap = preview,
                        previewForId = if (preview != null) item.id else null,
                    )
                }
            }
        }
    }

    private fun decodePreview(bytes: ByteArray): Bitmap? {
        val bmp = Engine.decodeBytes(bytes) ?: return null
        val max = 2048
        if (bmp.width <= max && bmp.height <= max) return bmp
        val scale = max.toFloat() / maxOf(bmp.width, bmp.height)
        val scaled = Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * scale).toInt().coerceAtLeast(1),
            (bmp.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }

    private data class SampleAsset(val name: String, val file: String)

    companion object {
        /** The demo images that ship with squoosh.app. */
        private val SAMPLE_ASSETS = listOf(
            SampleAsset("red-panda.jpg", "sample_panda.jpg"),
            SampleAsset("artwork.jpg", "sample_artwork.jpg"),
            SampleAsset("screenshot.png", "sample_screen.png"),
        )
    }
}
