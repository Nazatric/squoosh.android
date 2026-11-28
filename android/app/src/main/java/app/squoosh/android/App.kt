package app.squoosh.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun SquooshApp(
    appSettings: AppSettings,
    viewModel: SquooshViewModel = viewModel(),
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris -> if (uris.isNotEmpty()) viewModel.addUris(context, uris) }

    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) viewModel.exportZipToUri(context, uri) }

    // Android 8.x needs storage permission before writing to Pictures/.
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
        val message = state.message
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    // Saved app defaults seed the encode settings once per launch.
    LaunchedEffect(Unit) { viewModel.applyDefaults(appSettings.defaultEncodeSettings()) }

    var showSettings by remember { mutableStateOf(false) }
    var showAppSettings by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    // System back: leave app settings, then the editor, then let Android close.
    BackHandler(enabled = showAppSettings) { showAppSettings = false }
    BackHandler(enabled = !showAppSettings && state.screen == Screen.EDITOR) {
        viewModel.closeEditor()
    }

    if (showAppSettings) {
        SettingsScreen(
            appSettings = appSettings,
            snackbarHostState = snackbarHostState,
            onBack = { showAppSettings = false },
            onApplyDefaults = {
                viewModel.applyDefaults(appSettings.defaultEncodeSettings(), force = true)
                viewModel.showMessage("Defaults applied to this session")
            },
            onMessage = viewModel::showMessage,
        )
    } else when {
        state.images.isEmpty() -> StartScreen(
            snackbarHostState = snackbarHostState,
            offerSamples = appSettings.offerSamples,
            onPick = { pickLauncher.launch(arrayOf("image/*")) },
            onSamples = { viewModel.addSamples(context) },
            onOpenAppSettings = { showAppSettings = true },
        )

        state.screen == Screen.EDITOR && state.selected != null -> EditorScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onBack = { viewModel.closeEditor() },
            onPrevious = { viewModel.showPrevious(context) },
            onNext = { viewModel.showNext(context) },
            onCompress = { viewModel.processSelected(context) },
            onOpenSettings = { showSettings = true },
            onSave = { saveWithPermission { viewModel.saveSelected(context) } },
            onShare = { viewModel.shareSelected(context) },
            onRequestDelete = {
                val id = state.selectedId
                if (id != null) {
                    if (appSettings.askBeforeRemoving) pendingDeleteId = id else viewModel.remove(id)
                }
            },
        )

        else -> HomeScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onAdd = { pickLauncher.launch(arrayOf("image/*")) },
            onRequestClear = {
                if (appSettings.askBeforeRemoving) confirmClearAll = true else viewModel.clearAll()
            },
            onOpen = { viewModel.openEditor(context, it) },
            onOpenSettings = { showSettings = true },
            onOpenAppSettings = { showAppSettings = true },
            onCompressAll = { viewModel.processAll(context) },
            onExportZip = { zipLauncher.launch("squoosh-batch.zip") },
            onSaveAll = { saveWithPermission { viewModel.saveAll(context) } },
            onShareZip = { viewModel.shareZip(context) },
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            icon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null) },
            title = { Text("Remove all images?") },
            text = {
                Text(
                    "This clears the list so you can start over. Files you already saved " +
                        "stay in your gallery, and your originals are never touched.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        viewModel.clearAll()
                    },
                ) { Text("Remove all") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Keep them") }
            },
        )
    }

    val toDelete = state.images.firstOrNull { it.id == pendingDeleteId }
    if (toDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
            title = { Text("Remove this image?") },
            text = {
                Text(
                    "\"${toDelete.name}\" will be taken out of the list. The original file " +
                        "on your phone is not deleted.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = toDelete.id
                        pendingDeleteId = null
                        viewModel.remove(id)
                    },
                ) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            },
        )
    }

    if (showSettings) {
        SettingsSheet(
            settings = state.settings,
            imageWidth = state.selected?.width ?: state.images.firstOrNull()?.width ?: 0,
            imageHeight = state.selected?.height ?: state.images.firstOrNull()?.height ?: 0,
            onDismiss = { showSettings = false },
            onChange = viewModel::updateSettings,
        )
    }
}

@Composable
private fun StartScreen(
    snackbarHostState: SnackbarHostState,
    offerSamples: Boolean,
    onPick: () -> Unit,
    onSamples: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(112.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Compress,
                        contentDescription = null,
                        modifier = Modifier.size(52.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.size(12.dp))
                Text(
                    "Squoosh",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Smaller images, made on this phone.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.size(20.dp))
                Button(
                    onClick = onPick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.size(10.dp))
                    Text("Choose images", style = MaterialTheme.typography.titleSmall)
                }
                if (offerSamples) {
                    OutlinedButton(
                        onClick = onSamples,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.size(10.dp))
                        Text("Try the sample images")
                    }
                }
                TextButton(
                    onClick = onOpenAppSettings,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("App settings")
                }
                Spacer(Modifier.size(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        "No internet permission · nothing is uploaded",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "JPEG · PNG · WebP · AVIF · JPEG XL · GIF · QOI",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                )
            }
        }
    }
}
