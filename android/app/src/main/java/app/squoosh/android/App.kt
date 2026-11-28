package app.squoosh.android

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SquooshTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme() else lightColorScheme(),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquooshApp(viewModel: SquooshViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addUris(context, uris)
    }
    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) viewModel.exportZipToUri(context, uri)
    }
    var pendingSaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingSaveAction
        pendingSaveAction = null
        if (granted) {
            action?.invoke()
        } else {
            Toast.makeText(context, "Storage permission is needed to save", Toast.LENGTH_SHORT).show()
        }
    }
    // API 26-28 need WRITE_EXTERNAL_STORAGE before writing to Pictures/.
    val saveWithPermission: (() -> Unit) -> Unit = { action ->
        val needsPermission = Build.VERSION.SDK_INT <= 28 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingSaveAction = action
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            action()
        }
    }
    LaunchedEffect(state.message) {
        val msg = state.message
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Squoosh") },
                actions = {
                    if (state.images.isNotEmpty()) {
                        TextButton(onClick = { viewModel.clearAll() }) { Text("Clear") }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { pickLauncher.launch(arrayOf("image/*")) }) {
                Icon(Icons.Filled.Add, contentDescription = "Pick images")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.images.isEmpty()) {
                HeroCard(
                    onPick = { pickLauncher.launch(arrayOf("image/*")) },
                    onSample = { viewModel.addSample() },
                )
            } else {
                ImageStrip(
                    images = state.images,
                    selectedId = state.selectedId,
                    onSelect = { viewModel.select(context, it) },
                    onRemove = { viewModel.remove(it) },
                )
                val selected = state.images.firstOrNull { it.id == state.selectedId }
                if (selected != null) {
                    EditorSection(
                        state = state,
                        selected = selected,
                        onSettings = { viewModel.updateSettings(it) },
                        onProcess = { viewModel.processSelected(context) },
                        onSave = { saveWithPermission { viewModel.saveResult(context) } },
                        onShare = { viewModel.shareResult(context) },
                    )
                }
                BatchSection(
                    state = state,
                    onProcessAll = { viewModel.processAll(context) },
                    onExportZip = { zipLauncher.launch("squoosh-batch.zip") },
                    onSaveAll = { saveWithPermission { viewModel.saveAll(context) } },
                    onShareZip = { viewModel.shareZip(context) },
                )
            }
            AboutCard()
        }
    }
}

@Composable
private fun HeroCard(onPick: () -> Unit, onSample: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Squoosh for Android", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Compress images on-device — fast, private, offline. " +
                    "Same formats and options as squoosh.app, plus bulk processing.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onPick, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Pick images")
            }
            OutlinedButton(onClick = onSample, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Try a sample image")
            }
            Text("JPEG · PNG · WebP · AVIF · GIF · QOI", style = MaterialTheme.typography.bodySmall)
            Text("Resize · Rotate · Reduce palette · Compare · Bulk ZIP", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ImageStrip(
    images: List<PickedImage>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(images, key = { it.id }) { item ->
            val selected = item.id == selectedId
            Card(
                modifier = Modifier
                    .border(
                        if (selected) 2.dp else 0.dp,
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelect(item.id) },
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.thumb != null) {
                            Image(
                                bitmap = item.thumb.asImageBitmap(),
                                contentDescription = item.name,
                                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("—", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        IconButton(onClick = { onRemove(item.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove")
                        }
                    }
                    Text(
                        item.name,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${item.inputFormat} · ${item.width}×${item.height} · ${formatBytes(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditorSection(
    state: UiState,
    selected: PickedImage,
    onSettings: (EncodeSettings) -> Unit,
    onProcess: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    val settings = state.settings
    val editorBmp = state.editorBitmap
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(selected.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (state.editorLoading) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            } else if (editorBmp != null) {
                CompareView(before = editorBmp, after = state.previewBitmap)
                Text(
                    "Drag the divider to compare. Compress to see the result.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            HorizontalDivider()
            Text("Format", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            FlowChips(
                options = OutputFormat.entries,
                selected = settings.format,
                label = { it.label },
                enabled = { it.isAvailable() },
                onSelect = { onSettings(settings.withFormat(it)) },
            )
            if (!settings.format.isAvailable()) {
                Text(
                    "${settings.format.label} needs Android ${settings.format.minSdk}+",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (settings.format.supportsQuality) {
                Text("Quality: ${settings.quality}")
                Slider(
                    value = settings.quality.toFloat(),
                    onValueChange = { onSettings(settings.copy(quality = it.toInt())) },
                    valueRange = 0f..100f,
                )
            }
            if (settings.format.supportsLossless) {
                SettingRow("Lossless") {
                    Switch(
                        checked = settings.lossless,
                        onCheckedChange = { onSettings(settings.copy(lossless = it)) },
                    )
                }
            }
            HorizontalDivider()
            SettingRow("Resize") {
                Switch(
                    checked = settings.resizeEnabled,
                    onCheckedChange = { onSettings(settings.copy(resizeEnabled = it)) },
                )
            }
            if (settings.resizeEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = if (settings.resizeWidth == 0) "" else settings.resizeWidth.toString(),
                        onValueChange = { onSettings(settings.copy(resizeWidth = it.toIntOrNull() ?: 0)) },
                        label = { Text("Width") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = if (settings.resizeHeight == 0) "" else settings.resizeHeight.toString(),
                        onValueChange = { onSettings(settings.copy(resizeHeight = it.toIntOrNull() ?: 0)) },
                        label = { Text("Height") },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                val bw = editorBmp?.width ?: selected.width
                val bh = editorBmp?.height ?: selected.height
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onSettings(
                                settings.copy(
                                    resizeWidth = (bw / 2).coerceAtLeast(1),
                                    resizeHeight = (bh / 2).coerceAtLeast(1),
                                ),
                            )
                        },
                    ) { Text("50%") }
                    OutlinedButton(
                        onClick = {
                            onSettings(
                                settings.copy(
                                    resizeWidth = (bw / 4).coerceAtLeast(1),
                                    resizeHeight = (bh / 4).coerceAtLeast(1),
                                ),
                            )
                        },
                    ) { Text("25%") }
                    OutlinedButton(
                        onClick = { onSettings(settings.copy(resizeWidth = 0, resizeHeight = 0)) },
                    ) { Text("Original") }
                }
                FlowChips(
                    options = ResizeMethod.entries,
                    selected = settings.resizeMethod,
                    label = { it.label },
                    enabled = { true },
                    onSelect = { onSettings(settings.copy(resizeMethod = it)) },
                )
                SettingRow("Fit (center-crop to size)") {
                    Switch(
                        checked = settings.fitContain,
                        onCheckedChange = { onSettings(settings.copy(fitContain = it)) },
                    )
                }
            }
            HorizontalDivider()
            Text("Rotate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            FlowChips(
                options = listOf(0, 90, 180, 270),
                selected = settings.rotateDeg,
                label = { "$it°" },
                enabled = { true },
                onSelect = { onSettings(settings.copy(rotateDeg = it)) },
            )
            HorizontalDivider()
            SettingRow("Reduce palette (quantize)") {
                Switch(
                    checked = settings.quantizeEnabled,
                    onCheckedChange = { onSettings(settings.copy(quantizeEnabled = it)) },
                )
            }
            if (settings.quantizeEnabled) {
                Text("Colors: ${settings.quantizeColors}")
                Slider(
                    value = settings.quantizeColors.toFloat(),
                    onValueChange = { onSettings(settings.copy(quantizeColors = it.toInt())) },
                    valueRange = 2f..256f,
                )
                SettingRow("Dither") {
                    Switch(
                        checked = settings.dither,
                        onCheckedChange = { onSettings(settings.copy(dither = it)) },
                    )
                }
            }
            HorizontalDivider()
            Text("Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            FlowChips(
                options = PRESETS,
                selected = null,
                label = { it.name },
                enabled = { true },
                onSelect = { onSettings(it.settings) },
            )
            Button(
                onClick = onProcess,
                enabled = !state.processing && editorBmp != null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.processing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Compressing…")
                } else {
                    Text("Compress")
                }
            }
            val result = state.result
            if (result != null) {
                HorizontalDivider()
                if (result.error != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(result.error, style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (result.bytes != null) {
                    val newSize = result.bytes.size.toLong()
                    Text(result.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${formatBytes(result.originalBytes)} → ${formatBytes(newSize)} " +
                            "(${savingsPercent(result.originalBytes, newSize)}% smaller)",
                    )
                    Text("${result.width}×${result.height} · ${result.format.label} · ${result.elapsedMs} ms")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onSave) {
                            Icon(Icons.Filled.Done, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Save")
                        }
                        OutlinedButton(onClick = onShare) {
                            Icon(Icons.Filled.Share, contentDescription = null)
                            Spacer(Modifier.size(8.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchSection(
    state: UiState,
    onProcessAll: () -> Unit,
    onExportZip: () -> Unit,
    onSaveAll: () -> Unit,
    onShareZip: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Bulk (${state.images.size} image${if (state.images.size == 1) "" else "s"})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Button(
                onClick = onProcessAll,
                enabled = !state.batchRunning && state.images.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.batchRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Processing ${state.batchDone}/${state.batchTotal}…")
                } else {
                    Text("Process all with these settings")
                }
            }
            if (state.batchTotal > 0) {
                LinearProgressIndicator(
                    progress = state.batchDone.toFloat() / state.batchTotal.toFloat(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            for (item in state.images) {
                val r = state.batchResults[item.id]
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        r == null -> Icon(Icons.Filled.Info, contentDescription = null)
                        r.error != null -> Icon(Icons.Filled.Warning, contentDescription = null)
                        else -> Icon(Icons.Filled.Check, contentDescription = null)
                    }
                    Spacer(Modifier.size(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (r != null) {
                            if (r.error != null) {
                                Text(r.error, style = MaterialTheme.typography.bodySmall)
                            } else if (r.bytes != null) {
                                Text(
                                    "${formatBytes(r.originalBytes)} → ${formatBytes(r.bytes.size.toLong())} " +
                                        "(${savingsPercent(r.originalBytes, r.bytes.size.toLong())}% smaller)",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }
                }
            }
            val hasResults = state.batchResults.values.any { it.bytes != null }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onExportZip, enabled = hasResults) {
                    Text("Export ZIP")
                }
                OutlinedButton(onClick = onSaveAll, enabled = hasResults) {
                    Icon(Icons.Filled.Done, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Save all")
                }
                OutlinedButton(onClick = onShareZip, enabled = hasResults) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Share ZIP")
                }
            }
        }
    }
}

@Composable
private fun AboutCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("About", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "100% on-device. Nothing is uploaded. AVIF, JPEG XL and WebP v2 sample " +
                    "data decode fine, but Android only ships encoders for JPEG, PNG and WebP " +
                    "(AVIF output appears when your device provides one; JXL/WP2 would need WASM).",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SettingRow(label: String, control: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label)
        control()
    }
}

@Composable
private fun <T> FlowChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> Unit,
    enabled: (T) -> Boolean,
    onSelect: (T) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { label(option) },
                enabled = enabled(option),
            )
        }
    }
}

@Composable
private fun CompareView(before: Bitmap, after: Bitmap?) {
    var fraction by remember { mutableStateOf(0.5f) }
    val aspect = before.width.toFloat() / before.height.toFloat()
    val beforeImg = remember(before) { before.asImageBitmap() }
    val afterImg = remember(after) { after?.asImageBitmap() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    change.consume()
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(beforeImg, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            if (after != null && afterImg != null) {
                val rect = fitRect(after.width, after.height, size.width, size.height)
                val split = size.width * fraction
                val visibleW = (split - rect.left).coerceIn(0f, rect.width)
                if (visibleW > 0f) {
                    val srcFrac = visibleW / rect.width
                    val srcW = (after.width * srcFrac).toInt().coerceAtLeast(1)
                    drawImage(
                        image = afterImg,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(srcW, after.height),
                        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
                        dstSize = IntSize(visibleW.toInt(), rect.height.toInt()),
                    )
                }
                drawLine(
                    color = Color.White,
                    start = Offset(split, 0f),
                    end = Offset(split, size.height),
                    strokeWidth = 4f,
                )
                drawCircle(
                    color = Color.White,
                    radius = 16f,
                    center = Offset(split, size.height / 2f),
                )
            }
        }
        Text(
            "Before",
            modifier = Modifier.padding(8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
        if (after != null) {
            Text(
                "After",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}

private fun fitRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
    val scale = minOf(dstW / srcW, dstH / srcH)
    val w = srcW * scale
    val h = srcH * scale
    val left = (dstW - w) / 2f
    val top = (dstH - h) / 2f
    return Rect(Offset(left, top), Size(w, h))
}
