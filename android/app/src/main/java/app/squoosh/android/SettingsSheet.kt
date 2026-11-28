package app.squoosh.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsSheet(
    settings: EncodeSettings,
    imageWidth: Int,
    imageHeight: Int,
    onDismiss: () -> Unit,
    onChange: (EncodeSettings) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Output", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Everything below is applied when you press Compress.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // ---------------------------------------------------------- presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (preset in PRESETS) {
                    FilledTonalButton(onClick = { onChange(preset.settings) }) {
                        Text(preset.name)
                    }
                }
            }

            HorizontalDivider()

            // ---------------------------------------------------------- format
            SectionTitle("Format")
            Column {
                for (format in OutputFormat.entries) {
                    val available = format.isAvailable()
                    val selected = settings.format == format
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(
                                if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                            )
                            .clickable(enabled = available) { onChange(settings.withFormat(format)) }
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            enabled = available,
                        )
                        Spacer(Modifier.size(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                format.shortName(),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (available) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                },
                            )
                            Text(
                                if (available) {
                                    format.note
                                } else {
                                    "${format.note} · ${format.unavailableReason()}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (format == OutputFormat.WEBP) {
                            Text(
                                "Best",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        RoundedCornerShape(50),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (settings.format.supportsLossless) {
                ToggleRow(
                    title = "Lossless",
                    subtitle = "Keeps every pixel; quality slider is ignored",
                    checked = settings.lossless,
                    onCheckedChange = { onChange(settings.copy(lossless = it)) },
                )
            }

            // ---------------------------------------------------------- quality
            if (settings.format.supportsQuality && !settings.lossless) {
                HorizontalDivider()
                SectionTitle("Quality")
                val presets = listOf(50 to "Smaller", 75 to "Balanced", 90 to "Best")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    presets.forEachIndexed { index, (value, label) ->
                        SegmentedButton(
                            selected = settings.quality == value,
                            onClick = { onChange(settings.copy(quality = value)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = presets.size,
                            ),
                        ) { Text(label) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Slider(
                        value = settings.quality.toFloat(),
                        onValueChange = { onChange(settings.copy(quality = it.roundToInt())) },
                        valueRange = 0f..100f,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${settings.quality}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(
                    when {
                        settings.quality >= 90 -> "Almost indistinguishable, largest file."
                        settings.quality >= 70 -> "Sharp photos, sensible size."
                        settings.quality >= 45 -> "Perfect for sharing."
                        else -> "Smallest files, visible artefacts."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ---------------------------------------------------------- resize
            HorizontalDivider()
            SectionTitle("Resize")
            ToggleRow(
                title = "Resize",
                subtitle = when {
                    !settings.resizeEnabled ->
                        if (imageWidth > 0) "Off · keeping ${imageWidth}×${imageHeight}" else "Off"

                    settings.resizeByPercent -> "Scaling to ${settings.resizePercent}% of the original"
                    else -> "Scaling to exactly ${settings.resizeWidth}×${settings.resizeHeight}"
                },
                checked = settings.resizeEnabled,
                onCheckedChange = { onChange(settings.copy(resizeEnabled = it)) },
            )
            if (settings.resizeEnabled) {
                val resizemodes = listOf("Percent", "Exact size")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    resizemodes.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = (index == 0) == settings.resizeByPercent,
                            onClick = { onChange(settings.copy(resizeByPercent = index == 0)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = resizemodes.size,
                            ),
                        ) { Text(label) }
                    }
                }
                if (settings.resizeByPercent) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Slider(
                            value = settings.resizePercent.toFloat(),
                            onValueChange = {
                                onChange(settings.copy(resizePercent = it.roundToInt()))
                            },
                            valueRange = 10f..100f,
                            modifier = Modifier.weight(1f),
                        )
                        Text("${settings.resizePercent}%", style = MaterialTheme.typography.titleMedium)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (preset in listOf(25, 50, 75, 100)) {
                            FilledTonalButton(
                                onClick = { onChange(settings.copy(resizePercent = preset)) },
                            ) { Text("$preset%") }
                        }
                    }
                    Text(
                        "Percent scales every image in the batch, so mixed sizes stay consistent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumberField(
                            label = "Width",
                            value = settings.resizeWidth,
                            modifier = Modifier.weight(1f),
                        ) { width ->
                            val ratio = if (imageWidth > 0) {
                                imageHeight.toFloat() / imageWidth
                            } else {
                                1f
                            }
                            onChange(
                                settings.copy(
                                    resizeWidth = width,
                                    resizeHeight = if (width > 0) {
                                        (width * ratio).roundToInt().coerceAtLeast(1)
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
                        ) { height -> onChange(settings.copy(resizeHeight = height)) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onChange(
                                    settings.copy(
                                        resizeWidth = imageWidth,
                                        resizeHeight = imageHeight,
                                    ),
                                )
                            },
                        ) { Text("Original size") }
                        FilledTonalButton(
                            onClick = {
                                onChange(
                                    settings.copy(
                                        resizeWidth = (imageWidth / 2).coerceAtLeast(1),
                                        resizeHeight = (imageHeight / 2).coerceAtLeast(1),
                                    ),
                                )
                            },
                        ) { Text("Half") }
                    }
                    Text(
                        "Exact size stretches every image to these pixels.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val methods = ResizeMethod.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    methods.forEachIndexed { index, method ->
                        SegmentedButton(
                            selected = settings.resizeMethod == method,
                            onClick = { onChange(settings.copy(resizeMethod = method)) },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = methods.size,
                            ),
                        ) { Text(method.label) }
                    }
                }
                ToggleRow(
                    title = "Crop to fill",
                    subtitle = "Off: squash to size · On: centre-crop",
                    checked = settings.fitContain,
                    onCheckedChange = { onChange(settings.copy(fitContain = it)) },
                )
            }

            // ---------------------------------------------------------- rotate
            HorizontalDivider()
            SectionTitle("Rotate")
            val rotations = listOf(0 to "0°", 90 to "90°", 180 to "180°", 270 to "270°")
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                rotations.forEachIndexed { index, (degrees, label) ->
                    SegmentedButton(
                        selected = settings.rotateDeg == degrees,
                        onClick = { onChange(settings.copy(rotateDeg = degrees)) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = rotations.size,
                        ),
                    ) { Text(label) }
                }
            }

            // ---------------------------------------------------------- colours
            HorizontalDivider()
            SectionTitle("Colours")
            ToggleRow(
                title = "Reduce palette",
                subtitle = if (settings.quantizeEnabled) {
                    "${settings.quantizeColors} colours"
                } else {
                    "Ideal for icons, logos and screenshots"
                },
                checked = settings.quantizeEnabled,
                onCheckedChange = { onChange(settings.copy(quantizeEnabled = it)) },
            )
            if (settings.quantizeEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Slider(
                        value = settings.quantizeColors.toFloat(),
                        onValueChange = { onChange(settings.copy(quantizeColors = it.roundToInt())) },
                        valueRange = 2f..256f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${settings.quantizeColors}", style = MaterialTheme.typography.titleMedium)
                }
                ToggleRow(
                    title = "Dither",
                    subtitle = "Smoother gradients, slightly larger file",
                    checked = settings.dither,
                    onCheckedChange = { onChange(settings.copy(dither = it)) },
                )
            }
        }
    }
}
