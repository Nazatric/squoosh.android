package app.squoosh.android

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * App-level settings: appearance, defaults for new work, behaviour and storage.
 *
 * This is a real destination (not a sheet) because it holds app-wide state, and
 * it is reachable from the home screen and the start screen. System back and the
 * toolbar arrow both leave it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    appSettings: AppSettings,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onApplyDefaults: () -> Unit,
    onMessage: (String) -> Unit,
) {
    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var showClearCache by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }

    LaunchedEffect(cacheBytes == null) {
        if (cacheBytes == null) {
            cacheBytes = withContext(Dispatchers.IO) { appSettings.cacheSizeBytes() }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("App settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {

            // ---------------------------------------------------------- appearance
            SettingsGroup(
                title = "Appearance",
                subtitle = "How the app looks on this phone.",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Theme", style = MaterialTheme.typography.bodyLarge)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = appSettings.themeMode == mode,
                                onClick = { appSettings.updateThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size,
                                ),
                            ) {
                                Text(mode.label, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    Text(
                        when (appSettings.themeMode) {
                            ThemeMode.SYSTEM -> "Follows the phone's light or dark setting."
                            ThemeMode.LIGHT -> "Always light, whatever the phone does."
                            ThemeMode.DARK -> "Always dark, whatever the phone does."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                ToggleRow(
                    title = "OLED black",
                    subtitle = if (appSettings.themeMode == ThemeMode.LIGHT) {
                        "Pure black surfaces. Only visible in the dark theme."
                    } else {
                        "Pure black surfaces instead of dark grey. Saves power on OLED screens."
                    },
                    checked = appSettings.oledBlack,
                    onCheckedChange = { appSettings.updateOledBlack(it) },
                )

                ToggleRow(
                    title = "Dynamic colour",
                    subtitle = if (appSettings.supportsDynamicColor) {
                        "Take the accent colours from your wallpaper (Material You)."
                    } else {
                        "Needs Android 12 or newer. This phone keeps Squoosh's own palette."
                    },
                    checked = appSettings.dynamicColor && appSettings.supportsDynamicColor,
                    enabled = appSettings.supportsDynamicColor,
                    onCheckedChange = { appSettings.updateDynamicColor(it) },
                )
            }

            // -------------------------------------------------------------- defaults
            SettingsGroup(
                title = "Defaults for new images",
                subtitle = "Applied when the app starts. You can still change anything per image.",
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Format", style = MaterialTheme.typography.bodyLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (format in OutputFormat.entries) {
                            ChoicePill(
                                label = format.shortName(),
                                selected = appSettings.defaultFormat == format,
                                enabled = format.isAvailable(),
                                onClick = {
                                    appSettings.updateDefaultFormat(format)
                                    if (!format.supportsQuality) {
                                        appSettings.updateDefaultQuality(format.defaultQuality)
                                    }
                                },
                            )
                        }
                    }
                    Text(
                        unavailableFormatsNote(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (appSettings.defaultFormat.supportsQuality) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Quality", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "${appSettings.defaultQuality}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = appSettings.defaultQuality.toFloat(),
                            onValueChange = { appSettings.updateDefaultQuality(it.roundToInt()) },
                            valueRange = 1f..100f,
                            steps = 98,
                        )
                        Text(
                            "Higher keeps more detail and makes bigger files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ToggleRow(
                        title = "Resize by default",
                        subtitle = "Shrinks new images before compressing.",
                        checked = appSettings.defaultResize,
                        onCheckedChange = { appSettings.updateDefaultResize(it) },
                    )
                    if (appSettings.defaultResize) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Scale", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${appSettings.defaultResizePercent}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = appSettings.defaultResizePercent.toFloat(),
                            onValueChange = { appSettings.updateDefaultResizePercent(it.roundToInt()) },
                            valueRange = 5f..100f,
                            steps = 94,
                        )
                    }
                }

                TextButton(
                    onClick = onApplyDefaults,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Use these defaults right now")
                }
            }

            // ------------------------------------------------------------- behaviour
            SettingsGroup(title = "Behaviour") {
                ToggleRow(
                    title = "Ask before removing",
                    subtitle = "Confirms before clearing the list or dropping one image.",
                    checked = appSettings.askBeforeRemoving,
                    onCheckedChange = { appSettings.updateAskBeforeRemoving(it) },
                )
                ToggleRow(
                    title = "Offer sample images",
                    subtitle = "Shows the demo images on the start screen.",
                    checked = appSettings.offerSamples,
                    onCheckedChange = { appSettings.updateOfferSamples(it) },
                )
            }

            // --------------------------------------------------------------- storage
            SettingsGroup(title = "Storage") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Temporary files", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Shared files and ZIP exports wait here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        cacheBytes?.let { formatBytes(it) } ?: "…",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Your originals and saved photos are never touched.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showClearCache = true }) { Text("Clear") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reset all settings", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Back to the standard look and defaults.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showReset = true }) { Text("Reset") }
                }
            }

            // ----------------------------------------------------------------- about
            SettingsGroup(title = "About") {
                AboutRow("Version", BuildConfig.VERSION_NAME)
                AboutRow(
                    "Formats",
                    availableFormatsNote(),
                )
                AboutRow(
                    "Image editing",
                    "Everything happens on this phone. The app has no internet permission.",
                )
                AboutRow(
                    "Made from",
                    "squoosh.app, rebuilt natively. JPEG XL via jxl-coder (MIT).",
                )
            }
        }
    }

    if (showClearCache) {
        AlertDialog(
            onDismissRequest = { showClearCache = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
            title = { Text("Clear temporary files?") },
            text = {
                Text(
                    "Frees the space used by shared files and ZIP exports. Photos you " +
                        "already saved stay in your gallery.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCache = false
                        val ok = appSettings.clearCache()
                        onMessage(if (ok) "Temporary files cleared" else "Could not clear files")
                        cacheBytes = null
                    },
                ) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCache = false }) { Text("Cancel") }
            },
        )
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            icon = { Icon(Icons.Rounded.Check, contentDescription = null) },
            title = { Text("Reset all settings?") },
            text = { Text("Theme, defaults and behaviour go back to how they shipped.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReset = false
                        appSettings.resetToDefaults()
                        onMessage("Settings reset")
                    },
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showReset = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 4.dp),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp),
            )
        }
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** A selectable, text-labelled pill. Used instead of FilterChip (broken on this BOM). */
@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val background: Color = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest
        selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val foreground: Color = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(background)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = foreground,
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = foreground,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** Formats this device can produce, with the ones it cannot named honestly. */
private fun availableFormatsNote(): String {
    val ready = OutputFormat.entries.filter { it.isAvailable() }.map { it.shortName() }
    val missing = OutputFormat.entries.filterNot { it.isAvailable() }
    val base = ready.joinToString(" · ")
    if (missing.isEmpty()) return base
    val notes = missing.joinToString(", ") { "${it.shortName()} (${it.unavailableReason()})" }
    return "$base. Not here: $notes."
}

private fun unavailableFormatsNote(): String {
    val missing = OutputFormat.entries.filterNot { it.isAvailable() }
    if (missing.isEmpty()) {
        return "Every format is available on this phone."
    }
    return "Greyed out on this device: " +
        missing.joinToString(", ") { "${it.shortName()} (${it.unavailableReason()})" } + "."
}
