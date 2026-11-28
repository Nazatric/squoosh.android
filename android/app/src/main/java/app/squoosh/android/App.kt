package app.squoosh.android

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs
import kotlin.math.roundToInt

// ---------------------------------------------------------------- theme

private val LightColors = lightColorScheme(
    primary = Color(0xFF5B4DF6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5E0FF),
    onPrimaryContainer = Color(0xFF1B1140),
    secondaryContainer = Color(0xFFE5E0FF),
    onSecondaryContainer = Color(0xFF1B1140),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB9AFFF),
    onPrimary = Color(0xFF23167A),
    primaryContainer = Color(0xFF3A2DA8),
    onPrimaryContainer = Color(0xFFE5E0FF),
    secondaryContainer = Color(0xFF3A3358),
    onSecondaryContainer = Color(0xFFE5E0FF),
)

@Composable
fun SquooshTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content,
    )
}

// ---------------------------------------------------------------- screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquooshApp(viewModel: SquooshViewModel = viewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) viewModel.addUris(context, uris) }

    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) viewModel.exportZipToUri(context, uri) }

    // Android 8.x needs storage permission before we can write to Pictures/.
    var pendingSaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingSaveAction
        pendingSaveAction = null
        if (granted) action?.invoke()
        else Toast.makeText(context, "Storage permission is needed to save", Toast.LENGTH_SHORT).show()
    }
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
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Squoosh", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Compress images on this phone",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (state.images.isNotEmpty()) {
                        IconButton(onClick = { pickLauncher.launch(arrayOf("image/*")) }) {
                            Icon(Icons.Filled.Add, contentDescription = "Add images")
                        }
                        TextButton(onClick = { viewModel.clearAll() }) { Text("Clear") }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.images.isEmpty()) {
                StartCard(
                    onPick = { pickLauncher.launch(arrayOf("image/*")) },
                    onSample = { viewModel.addSample(context) },
                )
            } else {
                ImageStrip(
                    images = state.images,
                    selectedId = state.selectedId,
                    onSelect = { viewModel.select(context, it) },
                    onRemove = { viewModel.remove(it) },
                    onAdd = { pickLauncher.launch(arrayOf("image/*")) },
                )

                val selected = state.images.firstOrNull { it.id == state.selectedId }
                if (selected != null) {
                    PreviewCard(
                        selected = selected,
                        before = state.editorBitmap,
                        loading = state.editorLoading,
                        after = state.previewBitmap,
                        result = state.result,
                    )
                    SettingsCard(
                        settings = state.settings,
                        imageWidth = state.editorBitmap?.width ?: selected.width,
                        imageHeight = state.editorBitmap?.height ?: selected.height,
                        onChange = { viewModel.updateSettings(it) },
                    )
                    CompressCard(
                        settings = state.settings,
                        selected = selected,
                        processing = state.processing,
                        canCompress = state.editorBitmap != null && !state.editorLoading,
                        onCompress = { viewModel.processSelected(context) },
                        onSave = { saveWithPermission { viewModel.saveResult(context) } },
                        onShare = { viewModel.shareResult(context) },
                        result = state.result,
                    )
                }

                BulkCard(
                    state = state,
                    onProcessAll = { viewModel.processAll(context) },
                    onExportZip = { zipLauncher.launch("squoosh-batch.zip") },
                    onSaveAll = { saveWithPermission { viewModel.saveAll(context) } },
                    onShareZip = { viewModel.shareZip(context) },
                )
            }
            PrivacyCard()
            Spacer(Modifier.size(24.dp))
        }
    }
}

// ---------------------------------------------------------------- start / empty

@Composable
private fun StartCard(onPick: () -> Unit, onSample: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Make images smaller", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Pick a photo, choose a format, and Squoosh writes a smaller copy. " +
                    "Everything happens on this phone — the app has no internet permission.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onPick, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Choose images")
            }
            OutlinedButton(onClick = onSample, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Try the sample photo")
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            StartBullet("Pick one image or fifty — bulk mode applies the same settings to all of them.")
            StartBullet("Save to your gallery, share straight to another app, or export a ZIP.")
            StartBullet("No account, no upload, no tracking, works in aeroplane mode.")
        }
    }
}

@Composable
private fun StartBullet(text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            Icons.Filled.Check,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.size(8.dp))
        Text(text, style = MaterialTheme.typography.bodySmall)
    }
}

// ---------------------------------------------------------------- image strip

@Composable
private fun ImageStrip(
    images: List<PickedImage>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "${images.size} image${if (images.size == 1) "" else "s"} loaded — tap one to edit it",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(images, key = { it.id }) { item ->
                val isSelected = item.id == selectedId
                Card(
                    modifier = Modifier
                        .width(150.dp)
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp),
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelect(item.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    ),
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Box {
                            if (item.thumb != null) {
                                Image(
                                    bitmap = item.thumb.asImageBitmap(),
                                    contentDescription = item.name,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.4f)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.4f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surface),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text("No preview", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(
                                onClick = { onRemove(item.id) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(28.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        CircleShape,
                                    ),
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Remove image",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Spacer(Modifier.size(6.dp))
                        Text(
                            item.name,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            formatBytes(item.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = onAdd,
                    modifier = Modifier
                        .width(110.dp)
                        .aspectRatio(1f),
                    contentPadding = PaddingValues(4.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.size(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- preview / compare

@Composable
private fun PreviewCard(
    selected: PickedImage,
    before: Bitmap?,
    loading: Boolean,
    after: Bitmap?,
    result: ProcessedResult?,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                selected.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${selected.inputFormat} · ${selected.width}×${selected.height} · ${formatBytes(selected.sizeBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                loading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.4f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }

                before == null -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1.4f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Could not open this image",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    CompareView(before = before, after = after)
                    Text(
                        if (after == null) {
                            "This is the original. Press Compress to see the result here."
                        } else {
                            "Drag the round handle to compare. Swipe elsewhere to scroll."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (result != null && result.bytes != null) {
                        Text(
                            "Compressed: ${result.width}×${result.height} · " +
                                "${result.format.label.substringBefore(" (")} · ${result.elapsedMs} ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareView(before: Bitmap, after: Bitmap?) {
    var fraction by remember(after) { mutableStateOf(0.5f) }
    val aspect = before.width.toFloat() / before.height.toFloat()
    val beforeImg = remember(before) { before.asImageBitmap() }
    val afterImg = remember(after) { after?.asImageBitmap() }

    // Only grab the pointer when the drag starts on the handle. Anything else
    // (including edge swipes for back navigation) is left to the system.
    val dragModifier = if (after != null) {
        Modifier.pointerInput(after, aspect) {
            val grabRadius = 64.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val split = size.width * fraction
                if (abs(down.position.x - split) > grabRadius) return@awaitEachGesture
                down.consume()
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    fraction = (change.position.x / size.width).coerceIn(0f, 1f)
                    change.consume()
                }
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(dragModifier),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawImage(beforeImg, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            if (after != null && afterImg != null) {
                val rect = fitRect(after.width, after.height, size.width, size.height)
                val split = size.width * fraction
                val visibleW = (split - rect.left).coerceIn(0f, rect.width)
                if (visibleW > 0f) {
                    val srcW = (after.width * (visibleW / rect.width)).toInt().coerceAtLeast(1)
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
                    strokeWidth = 3f,
                )
                drawCircle(color = Color.White, radius = 22f, center = Offset(split, size.height / 2f))
                drawCircle(
                    color = Color(0xFF5B4DF6),
                    radius = 17f,
                    center = Offset(split, size.height / 2f),
                )
                // left/right arrows on the handle
                val cy = size.height / 2f
                drawLine(Color.White, Offset(split - 9f, cy), Offset(split - 4f, cy - 5f), strokeWidth = 2f)
                drawLine(Color.White, Offset(split - 9f, cy), Offset(split - 4f, cy + 5f), strokeWidth = 2f)
                drawLine(Color.White, Offset(split + 9f, cy), Offset(split + 4f, cy - 5f), strokeWidth = 2f)
                drawLine(Color.White, Offset(split + 9f, cy), Offset(split + 4f, cy + 5f), strokeWidth = 2f)
            }
        }
        Label("Original", Modifier.align(Alignment.TopStart))
        if (after != null) Label("Compressed", Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier
            .padding(8.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
    )
}

private fun fitRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): Rect {
    val scale = minOf(dstW / srcW, dstH / srcH)
    val w = srcW * scale
    val h = srcH * scale
    return Rect(Offset((dstW - w) / 2f, (dstH - h) / 2f), Size(w, h))
}

// ---------------------------------------------------------------- settings

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsCard(
    settings: EncodeSettings,
    imageWidth: Int,
    imageHeight: Int,
    onChange: (EncodeSettings) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "These apply to the selected image. Bulk mode at the bottom reuses them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider()

            StepHeader(title = "Quick presets")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (preset in PRESETS) {
                    Pill(
                        text = preset.name,
                        selected = settings.format == preset.settings.format &&
                            settings.quality == preset.settings.quality &&
                            settings.lossless == preset.settings.lossless &&
                            !settings.resizeEnabled &&
                            settings.rotateDeg == 0 &&
                            !settings.quantizeEnabled,
                        onClick = { onChange(preset.settings) },
                    )
                }
            }

            HorizontalDivider()

            StepHeader(step = 1, title = "Format", subtitle = "What the finished file will be")
            Column {
                for (format in OutputFormat.entries) {
                    FormatRow(
                        format = format,
                        selected = settings.format == format,
                        onSelect = { onChange(settings.withFormat(format)) },
                    )
                }
            }

            if (settings.format.supportsLossless) {
                ToggleRow(
                    title = "Lossless",
                    subtitle = if (settings.lossless) {
                        "Pixel-perfect, bigger file. Quality is ignored."
                    } else {
                        "Lossy compression — much smaller files."
                    },
                    checked = settings.lossless,
                    onChange = { onChange(settings.copy(lossless = it)) },
                )
            }

            if (settings.format.supportsQuality && !settings.lossless) {
                HorizontalDivider()
                StepHeader(step = 2, title = "Quality", subtitle = "Lower number = smaller file")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for ((value, name) in QUALITY_PRESETS) {
                        Pill(
                            text = "$name · $value",
                            selected = settings.quality == value,
                            onClick = { onChange(settings.copy(quality = value)) },
                        )
                    }
                }
                Text(
                    "Quality ${settings.quality}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
                Slider(
                    value = settings.quality.toFloat(),
                    onValueChange = { onChange(settings.copy(quality = it.roundToInt())) },
                    valueRange = 0f..100f,
                )
                Text(
                    when {
                        settings.quality >= 90 -> "Near-original quality, largest file."
                        settings.quality >= 70 -> "Good for photos you want to keep looking sharp."
                        settings.quality >= 45 -> "Great balance for sharing on messaging apps."
                        else -> "Tiny files, visible artefacts."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            HorizontalDivider()
            StepHeader(step = 3, title = "Size", subtitle = "Shrink the pixels before compressing")
            ToggleRow(
                title = "Resize",
                subtitle = if (settings.resizeEnabled && settings.resizeWidth > 0) {
                    "${imageWidth}×${imageHeight} → ${settings.resizeWidth}×${settings.resizeHeight}"
                } else {
                    "Off — keeping ${imageWidth}×${imageHeight}"
                },
                checked = settings.resizeEnabled,
                onChange = { enabled ->
                    onChange(
                        if (enabled && settings.resizeWidth <= 0) {
                            settings.copy(
                                resizeEnabled = true,
                                resizeWidth = imageWidth,
                                resizeHeight = imageHeight,
                            )
                        } else {
                            settings.copy(resizeEnabled = enabled)
                        },
                    )
                },
            )
            if (settings.resizeEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(
                        label = "Width",
                        value = settings.resizeWidth,
                        modifier = Modifier.weight(1f),
                    ) { newValue ->
                        val ratio = if (imageWidth > 0) imageHeight.toFloat() / imageWidth else 1f
                        onChange(
                            settings.copy(
                                resizeWidth = newValue,
                                resizeHeight = if (newValue > 0) {
                                    (newValue * ratio).roundToInt().coerceAtLeast(1)
                                } else {
                                    0
                                },
                            ),
                        )
                    }
                    NumberField(
                        label = "Height",
                        value = settings.resizeHeight,
                        modifier = Modifier.weight(1f),
                    ) { newValue -> onChange(settings.copy(resizeHeight = newValue)) }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Pill("50%") {
                        onChange(
                            settings.copy(
                                resizeWidth = (imageWidth / 2).coerceAtLeast(1),
                                resizeHeight = (imageHeight / 2).coerceAtLeast(1),
                            ),
                        )
                    }
                    Pill("25%") {
                        onChange(
                            settings.copy(
                                resizeWidth = (imageWidth / 4).coerceAtLeast(1),
                                resizeHeight = (imageHeight / 4).coerceAtLeast(1),
                            ),
                        )
                    }
                    Pill("Reset") {
                        onChange(
                            settings.copy(resizeWidth = imageWidth, resizeHeight = imageHeight),
                        )
                    }
                }
                Text(
                    "Resampling method",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (method in ResizeMethod.entries) {
                        Pill(
                            text = method.shortName(),
                            selected = settings.resizeMethod == method,
                            onClick = { onChange(settings.copy(resizeMethod = method)) },
                        )
                    }
                }
                ToggleRow(
                    title = "Crop to size",
                    subtitle = "Off: squash to the exact size. On: centre-crop to fill it.",
                    checked = settings.fitContain,
                    onChange = { onChange(settings.copy(fitContain = it)) },
                )
            }

            HorizontalDivider()
            StepHeader(step = 4, title = "Rotation", subtitle = "Straighten or flip the image")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((degrees, name) in ROTATIONS) {
                    Pill(
                        text = name,
                        selected = settings.rotateDeg == degrees,
                        onClick = { onChange(settings.copy(rotateDeg = degrees)) },
                    )
                }
            }

            HorizontalDivider()
            StepHeader(
                step = 5,
                title = "Colours",
                subtitle = "Reduce to a palette — ideal for icons and screenshots",
            )
            ToggleRow(
                title = "Reduce palette",
                subtitle = if (settings.quantizeEnabled) {
                    "${settings.quantizeColors} colours · ${if (settings.dither) "dithered" else "no dithering"}"
                } else {
                    "Off — keeping full colour"
                },
                checked = settings.quantizeEnabled,
                onChange = { onChange(settings.copy(quantizeEnabled = it)) },
            )
            if (settings.quantizeEnabled) {
                Text("Colours: ${settings.quantizeColors}", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.quantizeColors.toFloat(),
                    onValueChange = { onChange(settings.copy(quantizeColors = it.roundToInt())) },
                    valueRange = 2f..256f,
                )
                ToggleRow(
                    title = "Dithering",
                    subtitle = "Smoother gradients, slightly larger file.",
                    checked = settings.dither,
                    onChange = { onChange(settings.copy(dither = it)) },
                )
            }
        }
    }
}

private val QUALITY_PRESETS = listOf(50 to "Smaller", 75 to "Balanced", 90 to "Best")
private val ROTATIONS = listOf(0 to "None", 90 to "90°", 180 to "180°", 270 to "270°")

private fun ResizeMethod.shortName(): String = when (this) {
    ResizeMethod.TRIANGLE -> "Triangle"
    ResizeMethod.CATROM -> "Catmull-Rom"
    ResizeMethod.MITCHELL -> "Mitchell"
    ResizeMethod.LANCZOS3 -> "Lanczos3"
}

@Composable
private fun StepHeader(step: Int? = null, title: String, subtitle: String? = null) {
    Row(verticalAlignment = Alignment.Top) {
        if (step != null) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "$step",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.size(10.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FormatRow(format: OutputFormat, selected: Boolean, onSelect: () -> Unit) {
    val available = format.isAvailable()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            )
            .clickable(enabled = available) { onSelect() }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = available)
        Spacer(Modifier.size(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    format.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (available) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                    },
                )
                if (format == OutputFormat.WEBP) {
                    Spacer(Modifier.size(6.dp))
                    Badge("Recommended")
                }
            }
            Text(
                if (available) {
                    format.note
                } else {
                    "${format.note} · needs Android ${format.minSdk}+"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (available) 1f else 0.6f),
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun NumberField(
    label: String,
    value: Int,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit,
) {
    OutlinedTextField(
        value = if (value > 0) value.toString() else "",
        onValueChange = { text ->
            val digits = text.filter { it.isDigit() }.take(5)
            onChange(digits.toIntOrNull() ?: 0)
        },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun Badge(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pill(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = container,
            contentColor = content,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

// ---------------------------------------------------------------- compress + result

@Composable
private fun CompressCard(
    settings: EncodeSettings,
    selected: PickedImage,
    processing: Boolean,
    canCompress: Boolean,
    onCompress: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    result: ProcessedResult?,
) {
    val base = selected.name.substringBeforeLast('.').ifBlank { "image" }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Result",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                buildString {
                    append(settings.format.label.substringBefore(" ("))
                    if (settings.lossless) append(" · lossless")
                    else if (settings.format.supportsQuality) append(" · quality ${settings.quality}")
                    if (settings.resizeEnabled && settings.resizeWidth > 0) {
                        append(" · ${settings.resizeWidth}×${settings.resizeHeight}")
                    }
                    if (settings.rotateDeg != 0) append(" · ${settings.rotateDeg}°")
                    if (settings.quantizeEnabled) append(" · ${settings.quantizeColors} colours")
                    append(" → $base.${settings.format.extension}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onCompress,
                enabled = canCompress && !processing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (processing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Compressing…")
                } else {
                    Text("Compress")
                }
            }
            if (result == null) {
                Text(
                    "Nothing compressed yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (result.error != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.size(8.dp))
                    Text(result.error, style = MaterialTheme.typography.bodyMedium)
                }
            } else if (result.bytes != null) {
                val newSize = result.bytes.size.toLong()
                val pct = savingsPercent(result.originalBytes, newSize)
                HorizontalDivider()
                Text(
                    result.fileName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${formatBytes(result.originalBytes)} → ${formatBytes(newSize)} · " +
                        if (pct >= 0) "$pct% smaller" else "${-pct}% bigger",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (pct >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Text(
                    "${result.width}×${result.height} · ${result.format.label.substringBefore(" (")} · ${result.elapsedMs} ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSave, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Done, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Save to gallery")
                    }
                    OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Share")
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- bulk

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BulkCard(
    state: UiState,
    onProcessAll: () -> Unit,
    onExportZip: () -> Unit,
    onSaveAll: () -> Unit,
    onShareZip: () -> Unit,
) {
    val count = state.images.size
    val hasResults = state.batchResults.values.any { it.bytes != null }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Bulk", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Runs the settings above on all $count image${if (count == 1) "" else "s"} at once.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onProcessAll,
                enabled = !state.batchRunning && count > 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.batchRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Compressing ${state.batchDone} of ${state.batchTotal}…")
                } else {
                    Text("Compress all $count")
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
                        r == null -> Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        r.error != null -> Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.error,
                        )

                        else -> Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            when {
                                r == null -> "Waiting"
                                r.error != null -> r.error
                                r.bytes != null -> {
                                    val newSize = r.bytes.size.toLong()
                                    val pct = savingsPercent(r.originalBytes, newSize)
                                    "${formatBytes(r.originalBytes)} → ${formatBytes(newSize)} · " +
                                        if (pct >= 0) "$pct% smaller" else "${-pct}% bigger"
                                }

                                else -> ""
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = onExportZip, enabled = hasResults) { Text("Export ZIP") }
                OutlinedButton(onClick = onSaveAll, enabled = hasResults) { Text("Save all") }
                OutlinedButton(onClick = onShareZip, enabled = hasResults) { Text("Share ZIP") }
            }
        }
    }
}

// ---------------------------------------------------------------- privacy

@Composable
private fun PrivacyCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("Private by design", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "This app has no internet permission, so no image, filename or usage data can leave " +
                    "your phone. Everything is decoded, resized and encoded locally.",
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.size(2.dp))
            Text(
                "Formats: JPEG, PNG, WebP (lossy and lossless), GIF, QOI, plus AVIF where the " +
                    "device provides an encoder. AVIF, JPEG XL and WebP v2 files can be opened, but " +
                    "Android has no encoder for JXL/WP2.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
