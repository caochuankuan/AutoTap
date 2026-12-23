package com.autotap.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.autotap.app.data.FlowExportBundle
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.FlowStep
import com.autotap.app.model.LogEntry
import com.autotap.app.model.LogLevel
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.TaskFlow
import com.autotap.app.model.label
import com.autotap.app.model.summary
import com.autotap.app.ui.components.AboutGuideDialog
import com.autotap.app.ui.components.BottomDockBar
import com.autotap.app.ui.components.NewFlowDialog
import com.autotap.app.ui.components.PopupWatcherDialog
import com.autotap.app.ui.components.PrimaryActionButton
import com.autotap.app.ui.components.RenameFlowDialog
import com.autotap.app.ui.components.SecondaryActionButton
import com.autotap.app.ui.components.SmallIconAction
import com.autotap.app.ui.components.StepEditorDialog
import com.autotap.app.ui.components.TagBadge
import com.autotap.app.ui.components.TransferDialog
import com.autotap.app.ui.components.stepAccent
import com.autotap.app.ui.components.stepIcon
import com.autotap.app.ui.theme.AmberAccent
import com.autotap.app.ui.theme.AmberContainer
import com.autotap.app.ui.theme.AutoTapTheme
import com.autotap.app.ui.theme.BorderHairline
import com.autotap.app.ui.theme.ConsoleBg
import com.autotap.app.ui.theme.ConsoleBorder
import com.autotap.app.ui.theme.ConsoleHeaderBg
import com.autotap.app.ui.theme.ConsoleMuted
import com.autotap.app.ui.theme.ConsoleText
import com.autotap.app.ui.theme.DangerRed
import com.autotap.app.ui.theme.ModeAmber
import com.autotap.app.ui.theme.ModeBlue
import com.autotap.app.ui.theme.ModeTeal
import com.autotap.app.ui.theme.StepOpen
import com.autotap.app.ui.theme.StepOpenSoft
import com.autotap.app.ui.theme.SurfaceCard
import com.autotap.app.ui.theme.SurfaceSubtle
import com.autotap.app.ui.theme.TealContainer
import com.autotap.app.ui.theme.TealOnContainer
import com.autotap.app.ui.theme.TealPrimary
import com.autotap.app.ui.theme.TealSoft
import com.autotap.app.ui.theme.TextPrimary
import com.autotap.app.ui.theme.TextSecondary
import com.autotap.app.ui.theme.TextTertiary

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    private var pendingExportJson: String? = null
    private val pendingImportText = mutableStateOf<String?>(null)

    private val exportDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val payload = pendingExportJson
        pendingExportJson = null
        if (uri == null || payload == null) return@registerForActivityResult
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream")
        }.onSuccess {
            viewModel.appendLog(LogLevel.SUCCESS, getString(R.string.log_exported))
            Toast.makeText(this, getString(R.string.toast_exported), Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            viewModel.appendLog(
                LogLevel.ERROR,
                getString(R.string.log_export_failed, err.message ?: "unknown"),
            )
            Toast.makeText(this, getString(R.string.toast_export_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private val importDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Cannot open input stream")
        }.onSuccess { text ->
            pendingImportText.value = text
        }.onFailure { err ->
            viewModel.appendLog(
                LogLevel.ERROR,
                getString(R.string.log_read_failed, err.message ?: "unknown"),
            )
            Toast.makeText(this, getString(R.string.toast_read_failed), Toast.LENGTH_SHORT).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> }

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { _ ->
        if (Settings.canDrawOverlays(this)) {
            viewModel.startFloatingPicker()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        setContent {
            AutoTapTheme {
                val state by viewModel.uiState.collectAsState()
                val incomingImport by pendingImportText
                AutoTapScreen(
                    state = state,
                    onSelectMode = viewModel::selectMode,
                    onRefreshStatus = viewModel::refreshBackendStatus,
                    onSetupAction = viewModel::handleSetupAction,
                    onSelectFlow = viewModel::selectFlow,
                    onAddFlow = viewModel::addFlow,
                    onDuplicateFlow = viewModel::duplicateSelectedFlow,
                    onRenameFlow = viewModel::renameSelectedFlow,
                    onDeleteFlow = viewModel::deleteSelectedFlow,
                    onAddStep = viewModel::addStep,
                    onUpdateStep = viewModel::updateStep,
                    onDeleteStep = viewModel::deleteStep,
                    onMoveStep = viewModel::moveStep,
                    onRun = viewModel::runSelectedFlow,
                    onStop = viewModel::stopFlow,
                    onTogglePicker = ::toggleFloatingPicker,
                    onSaveWatcher = viewModel::updateWatcherConfig,
                    pendingImportText = incomingImport,
                    onClearPendingImport = { pendingImportText.value = null },
                    onBuildExportJson = viewModel::exportFlowsJson,
                    onCopyJson = ::copyJsonToClipboard,
                    onShareJson = ::shareJsonText,
                    onRequestExportFile = ::launchExportFile,
                    onRequestImportFile = {
                        importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onReadClipboard = ::readClipboardText,
                    onParseImport = viewModel::parseImportBundle,
                    onConfirmImport = viewModel::applyImportBundle,
                    onClearLogs = viewModel::clearLogs,
                )
            }
        }
    }

    private fun copyJsonToClipboard(json: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("AutoTap Flows", json))
        viewModel.appendLog(LogLevel.SUCCESS, getString(R.string.log_copied))
        Toast.makeText(this, getString(R.string.toast_copied), Toast.LENGTH_SHORT).show()
    }

    private fun readClipboardText(): String {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        return cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
    }

    private fun shareJsonText(json: String, singleFlow: Boolean) {
        val title = getString(
            if (singleFlow) R.string.transfer_share_title_single else R.string.transfer_share_title_all
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, json)
        }
        startActivity(Intent.createChooser(intent, title))
    }

    private fun launchExportFile(json: String, singleFlow: Boolean) {
        pendingExportJson = json
        exportDocumentLauncher.launch(viewModel.suggestedExportFileName(singleFlow))
    }

    private fun toggleFloatingPicker() {
        if (viewModel.uiState.value.overlayActive) {
            viewModel.stopFloatingPicker()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName"),
            )
            overlayPermissionLauncher.launch(intent)
            return
        }
        viewModel.startFloatingPicker()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshBackendStatus()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun AutoTapScreen(
    state: MainUiState,
    onSelectMode: (ExecutionMode) -> Unit,
    onRefreshStatus: () -> Unit,
    onSetupAction: () -> Unit,
    onSelectFlow: (String) -> Unit,
    onAddFlow: (String) -> Unit,
    onDuplicateFlow: () -> Unit,
    onRenameFlow: (String) -> Unit,
    onDeleteFlow: () -> Unit,
    onAddStep: (FlowStep) -> Unit,
    onUpdateStep: (FlowStep) -> Unit,
    onDeleteStep: (String) -> Unit,
    onMoveStep: (Int, Int) -> Unit,
    onRun: () -> Unit,
    onStop: () -> Unit,
    onTogglePicker: () -> Unit,
    onSaveWatcher: (PopupWatcherConfig) -> Unit,
    pendingImportText: String?,
    onClearPendingImport: () -> Unit,
    onBuildExportJson: (singleFlow: Boolean, includeWatcher: Boolean) -> String,
    onCopyJson: (String) -> Unit,
    onShareJson: (String, Boolean) -> Unit,
    onRequestExportFile: (json: String, singleFlow: Boolean) -> Unit,
    onRequestImportFile: () -> Unit,
    onReadClipboard: () -> String,
    onParseImport: (String) -> Result<FlowExportBundle>,
    onConfirmImport: (bundle: FlowExportBundle, replaceAll: Boolean, applyWatcher: Boolean) -> Unit,
    onClearLogs: () -> Unit,
) {
    var editingStep by remember { mutableStateOf<FlowStep?>(null) }
    var showStepEditor by remember { mutableStateOf(false) }
    var showNewFlowDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showWatcherDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }

    val currentFlow = state.selectedFlow

    if (showStepEditor) {
        StepEditorDialog(
            initial = editingStep,
            installedApps = state.installedApps,
            onDismiss = {
                showStepEditor = false
                editingStep = null
            },
            onSave = { step ->
                if (editingStep == null) onAddStep(step) else onUpdateStep(step)
                showStepEditor = false
                editingStep = null
            },
        )
    }

    if (showNewFlowDialog) {
        NewFlowDialog(
            onDismiss = { showNewFlowDialog = false },
            onCreate = { name ->
                onAddFlow(name)
                showNewFlowDialog = false
            },
        )
    }

    if (showRenameDialog && currentFlow != null) {
        RenameFlowDialog(
            currentName = currentFlow.name,
            onDismiss = { showRenameDialog = false },
            onRename = { newName ->
                onRenameFlow(newName)
                showRenameDialog = false
            },
        )
    }

    if (showWatcherDialog) {
        PopupWatcherDialog(
            config = state.watcherConfig,
            onDismiss = { showWatcherDialog = false },
            onSave = { cfg ->
                onSaveWatcher(cfg)
                showWatcherDialog = false
            },
        )
    }

    if (showAboutDialog) {
        AboutGuideDialog(
            onDismiss = { showAboutDialog = false },
        )
    }

    if (showTransferDialog) {
        TransferDialog(
            currentFlowName = currentFlow?.name.orEmpty().ifBlank { stringResource(R.string.default_flow_unnamed) },
            totalFlowCount = state.flows.size,
            pendingImportText = pendingImportText,
            onClearPendingImport = onClearPendingImport,
            onBuildExportJson = onBuildExportJson,
            onCopyJson = onCopyJson,
            onShareJson = onShareJson,
            onRequestExportFile = onRequestExportFile,
            onRequestImportFile = onRequestImportFile,
            onReadClipboard = onReadClipboard,
            onParseImport = onParseImport,
            onConfirmImport = { bundle, replaceAll, applyWatcher ->
                onConfirmImport(bundle, replaceAll, applyWatcher)
                showTransferDialog = false
            },
            onDismiss = { showTransferDialog = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppHeaderBar(
                mode = state.mode,
                ready = state.backendStatus.ready,
                running = state.running,
                overlayActive = state.overlayActive,
                watcherEnabled = state.watcherConfig.enabled,
                onSelectMode = onSelectMode,
                onSetupAction = onSetupAction,
                onNewFlow = { showNewFlowDialog = true },
                onDuplicateFlow = onDuplicateFlow,
                onRenameFlow = { if (currentFlow != null) showRenameDialog = true },
                onOpenTransfer = { showTransferDialog = true },
                onDeleteFlow = onDeleteFlow,
                onOpenAbout = { showAboutDialog = true },
                onOpenWatcher = { showWatcherDialog = true },
                onTogglePicker = onTogglePicker,
                onRefreshStatus = onRefreshStatus,
            )
        },
        bottomBar = {
            BottomDockBar {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SecondaryActionButton(
                        text = stringResource(R.string.action_add_step),
                        icon = Icons.Outlined.Add,
                        onClick = {
                            editingStep = null
                            showStepEditor = true
                        },
                        modifier = Modifier.weight(1f),
                        height = 46.dp,
                    )
                    if (state.running) {
                        PrimaryActionButton(
                            text = stringResource(R.string.action_stop_flow),
                            icon = Icons.Outlined.Stop,
                            onClick = onStop,
                            containerColor = DangerRed,
                            modifier = Modifier.weight(1.3f),
                            height = 46.dp,
                        )
                    } else {
                        PrimaryActionButton(
                            text = stringResource(R.string.action_run_flow),
                            icon = Icons.Outlined.PlayArrow,
                            onClick = onRun,
                            modifier = Modifier.weight(1.3f),
                            height = 46.dp,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 18.dp),
        ) {
            if (!state.backendStatus.ready) {
                item {
                    PendingStatusBanner(
                        status = state.backendStatus,
                        onSetupAction = onSetupAction,
                    )
                }
            }

            item {
                FlowStripSection(
                    flows = state.flows,
                    selectedFlowId = currentFlow?.id.orEmpty(),
                    onSelectFlow = onSelectFlow,
                )
            }

            if (currentFlow != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.section_steps),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary,
                        )
                        TagBadge(
                            text = stringResource(R.string.steps_count, currentFlow.steps.size),
                            textColor = TextSecondary,
                            bgColor = SurfaceSubtle,
                        )
                    }
                }

                if (currentFlow.steps.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, BorderHairline),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.steps_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextTertiary,
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = currentFlow.steps,
                        key = { _, step -> step.id },
                    ) { index, step ->
                        StepRow(
                            index = index,
                            total = currentFlow.steps.size,
                            step = step,
                            active = state.activeStepIndex == index,
                            onEdit = {
                                editingStep = step
                                showStepEditor = true
                            },
                            onMoveUp = { onMoveStep(index, -1) },
                            onMoveDown = { onMoveStep(index, 1) },
                            onDelete = { onDeleteStep(step.id) },
                        )
                    }
                }
            }

            item {
                LogConsoleSection(
                    logs = state.logs,
                    onClear = onClearLogs,
                )
            }
        }
    }
}

@Composable
private fun AppHeaderBar(
    mode: ExecutionMode,
    ready: Boolean,
    running: Boolean,
    overlayActive: Boolean,
    watcherEnabled: Boolean,
    onSelectMode: (ExecutionMode) -> Unit,
    onSetupAction: () -> Unit,
    onNewFlow: () -> Unit,
    onDuplicateFlow: () -> Unit,
    onRenameFlow: () -> Unit,
    onOpenTransfer: () -> Unit,
    onDeleteFlow: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenWatcher: () -> Unit,
    onTogglePicker: () -> Unit,
    onRefreshStatus: () -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val modeLabel = mode.label(context)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .background(TealPrimary, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.TouchApp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HeaderStatusPill(
                    text = when {
                        running -> stringResource(R.string.status_running)
                        ready -> modeLabel
                        else -> stringResource(R.string.status_pending_short, modeLabel)
                    },
                    dotColor = when {
                        running -> StepOpen
                        ready -> TealPrimary
                        else -> AmberAccent
                    },
                    textColor = when {
                        running -> StepOpen
                        ready -> TealOnContainer
                        else -> AmberAccent
                    },
                    bgColor = when {
                        running -> StepOpenSoft
                        ready -> TealContainer
                        else -> AmberContainer
                    },
                    onClick = {
                        if (!ready) onSetupAction() else menuExpanded = true
                    },
                )
            }
            Box {
                SmallIconAction(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(R.string.action_more_options),
                    onClick = { menuExpanded = true },
                    tint = TextPrimary,
                    bgColor = SurfaceSubtle,
                    borderColor = BorderHairline,
                    size = 34.dp,
                    iconSize = 19.dp,
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    modifier = Modifier
                        .background(SurfaceCard)
                        .border(1.dp, BorderHairline, RoundedCornerShape(8.dp)),
                    shape = RoundedCornerShape(8.dp),
                    containerColor = SurfaceCard,
                ) {
                    MenuGroupLabel(stringResource(R.string.menu_group_mode))
                    ModeMenuItem(
                        label = stringResource(R.string.mode_accessibility),
                        icon = Icons.Outlined.AccessibilityNew,
                        accent = ModeBlue,
                        selected = mode == ExecutionMode.ACCESSIBILITY,
                        ready = mode == ExecutionMode.ACCESSIBILITY && ready,
                        onClick = {
                            menuExpanded = false
                            onSelectMode(ExecutionMode.ACCESSIBILITY)
                        },
                    )
                    ModeMenuItem(
                        label = stringResource(R.string.mode_shizuku),
                        icon = Icons.Outlined.Bolt,
                        accent = ModeTeal,
                        selected = mode == ExecutionMode.SHIZUKU,
                        ready = mode == ExecutionMode.SHIZUKU && ready,
                        onClick = {
                            menuExpanded = false
                            onSelectMode(ExecutionMode.SHIZUKU)
                        },
                    )
                    ModeMenuItem(
                        label = stringResource(R.string.mode_root),
                        icon = Icons.Outlined.AdminPanelSettings,
                        accent = ModeAmber,
                        selected = mode == ExecutionMode.ROOT,
                        ready = mode == ExecutionMode.ROOT && ready,
                        onClick = {
                            menuExpanded = false
                            onSelectMode(ExecutionMode.ROOT)
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_refresh_status),
                        icon = Icons.Outlined.Refresh,
                        onClick = {
                            menuExpanded = false
                            onRefreshStatus()
                        },
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = BorderHairline,
                    )
                    MenuGroupLabel(stringResource(R.string.menu_group_flow))
                    ActionMenuItem(
                        label = stringResource(R.string.menu_new_flow),
                        icon = Icons.Outlined.Add,
                        iconTint = TealPrimary,
                        onClick = {
                            menuExpanded = false
                            onNewFlow()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_duplicate_flow),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = {
                            menuExpanded = false
                            onDuplicateFlow()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_rename_flow),
                        icon = Icons.Outlined.DriveFileRenameOutline,
                        onClick = {
                            menuExpanded = false
                            onRenameFlow()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_import_export),
                        icon = Icons.Outlined.ImportExport,
                        onClick = {
                            menuExpanded = false
                            onOpenTransfer()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_delete_flow),
                        icon = Icons.Outlined.Delete,
                        textColor = DangerRed,
                        iconTint = DangerRed,
                        onClick = {
                            menuExpanded = false
                            onDeleteFlow()
                        },
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = BorderHairline,
                    )
                    MenuGroupLabel(stringResource(R.string.menu_group_tools))
                    ActionMenuItem(
                        label = stringResource(R.string.menu_floating_picker),
                        icon = Icons.Outlined.Radar,
                        badge = stringResource(if (overlayActive) R.string.action_on else R.string.action_off),
                        badgeActive = overlayActive,
                        onClick = {
                            menuExpanded = false
                            onTogglePicker()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_popup_watcher),
                        icon = Icons.Outlined.Shield,
                        badge = stringResource(if (watcherEnabled) R.string.action_on else R.string.action_off),
                        badgeActive = watcherEnabled,
                        onClick = {
                            menuExpanded = false
                            onOpenWatcher()
                        },
                    )
                    ActionMenuItem(
                        label = stringResource(R.string.menu_about),
                        icon = Icons.Outlined.Info,
                        onClick = {
                            menuExpanded = false
                            onOpenAbout()
                        },
                    )
                }
            }
        }
        HorizontalDivider(color = BorderHairline)
    }
}

@Composable
private fun HeaderStatusPill(
    text: String,
    dotColor: Color,
    textColor: Color,
    bgColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(dotColor, CircleShape),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuGroupLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiary,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
    )
}

@Composable
private fun ModeMenuItem(
    label: String,
    icon: ImageVector,
    accent: Color,
    selected: Boolean,
    ready: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(if (ready) TealPrimary else AmberAccent, CircleShape),
                    )
                }
            }
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = {
            if (selected) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = TealPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        },
        onClick = onClick,
    )
}

@Composable
private fun ActionMenuItem(
    label: String,
    icon: ImageVector,
    textColor: Color = TextPrimary,
    iconTint: Color = TextSecondary,
    badge: String? = null,
    badgeActive: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = if (badge != null) {
            {
                TagBadge(
                    text = badge,
                    textColor = if (badgeActive) TealPrimary else TextTertiary,
                    bgColor = if (badgeActive) TealSoft else SurfaceSubtle,
                )
            }
        } else {
            null
        },
        onClick = onClick,
    )
}

@Composable
private fun PendingStatusBanner(
    status: BackendStatus,
    onSetupAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AmberContainer.copy(alpha = 0.65f))
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = AmberAccent,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = status.detail,
                style = MaterialTheme.typography.bodySmall,
                color = AmberAccent,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (status.canRequestSetup && status.setupActionLabel.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onSetupAction),
                shape = RoundedCornerShape(6.dp),
                color = AmberAccent,
            ) {
                Text(
                    text = status.setupActionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
    HorizontalDivider(color = BorderHairline)
}

@Composable
private fun FlowStripSection(
    flows: List<TaskFlow>,
    selectedFlowId: String,
    onSelectFlow: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceCard)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        flows.forEach { flow ->
            val selected = flow.id == selectedFlowId
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .clickable { onSelectFlow(flow.id) },
                shape = RoundedCornerShape(7.dp),
                color = if (selected) TextPrimary else SurfaceSubtle,
                border = if (selected) null else BorderStroke(1.dp, BorderHairline),
            ) {
                Text(
                    text = flow.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) Color.White else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
    }
    HorizontalDivider(color = BorderHairline)
}

@Composable
private fun StepRow(
    index: Int,
    total: Int,
    step: FlowStep,
    active: Boolean,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val (accent, accentBg) = stepAccent(step.type)
    val borderColor = if (active) TealPrimary else BorderHairline
    val bgColor = if (active) TealSoft else SurfaceCard

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable { onEdit() },
        shape = RoundedCornerShape(8.dp),
        color = bgColor,
        border = BorderStroke(if (active) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(
                        color = if (active) TealPrimary else accentBg,
                        shape = RoundedCornerShape(7.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = stepIcon(step.type),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (active) Color.White else accent,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) TealPrimary else TextTertiary,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = step.type.label(context),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimary,
                    )
                    if (active) {
                        TagBadge(
                            text = stringResource(R.string.step_badge_running),
                            textColor = Color.White,
                            bgColor = TealPrimary,
                        )
                    } else if (step.optional) {
                        TagBadge(
                            text = stringResource(R.string.step_badge_optional),
                            textColor = AmberAccent,
                            bgColor = AmberContainer,
                        )
                    }
                }
                Text(
                    text = step.summary(context),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    fontFamily = if (step.type == StepType.OPEN_APP || step.type == StepType.TAP_POINT) {
                        FontFamily.Monospace
                    } else {
                        FontFamily.SansSerif
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            SmallIconAction(
                icon = Icons.Outlined.ArrowUpward,
                contentDescription = stringResource(R.string.action_move_up),
                onClick = onMoveUp,
                enabled = index > 0,
                size = 28.dp,
                iconSize = 15.dp,
            )
            SmallIconAction(
                icon = Icons.Outlined.ArrowDownward,
                contentDescription = stringResource(R.string.action_move_down),
                onClick = onMoveDown,
                enabled = index < total - 1,
                size = 28.dp,
                iconSize = 15.dp,
            )
            SmallIconAction(
                icon = Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.action_edit),
                onClick = onEdit,
                size = 28.dp,
                iconSize = 15.dp,
            )
            SmallIconAction(
                icon = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.action_delete),
                onClick = onDelete,
                tint = DangerRed.copy(alpha = 0.8f),
                size = 28.dp,
                iconSize = 15.dp,
            )
        }
    }
}

@Composable
private fun LogConsoleSection(
    logs: List<LogEntry>,
    onClear: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            color = ConsoleBg,
            border = BorderStroke(1.dp, ConsoleBorder),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ConsoleHeaderBg)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = null,
                            tint = Color(0xFF5EEAD4),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.console_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = ConsoleText,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Box(
                            modifier = Modifier
                                .background(ConsoleBorder, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "${logs.size}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = ConsoleMuted,
                            )
                        }
                    }
                    SmallIconAction(
                        icon = Icons.Outlined.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear_logs),
                        onClick = onClear,
                        tint = ConsoleMuted,
                        size = 28.dp,
                        iconSize = 16.dp,
                    )
                }
                HorizontalDivider(color = ConsoleBorder)
                if (logs.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 128.dp)
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 5.dp)
                                .size(6.dp)
                                .background(ConsoleMuted.copy(alpha = 0.6f), CircleShape),
                        )
                        Text(
                            text = stringResource(R.string.console_waiting),
                            color = ConsoleMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 128.dp, max = 260.dp),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(logs) { entry ->
                            val color = when (entry.level) {
                                LogLevel.INFO -> ConsoleText
                                LogLevel.SUCCESS -> Color(0xFF5EEAD4)
                                LogLevel.WARN -> Color(0xFFFCD34D)
                                LogLevel.ERROR -> Color(0xFFFCA5A5)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = entry.time,
                                    color = ConsoleMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                )
                                Text(
                                    text = entry.message,
                                    color = color,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
