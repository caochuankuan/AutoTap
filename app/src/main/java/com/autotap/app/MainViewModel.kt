package com.autotap.app

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.autotap.app.backend.AccessibilityAutomationBackend
import com.autotap.app.backend.AutomationBackend
import com.autotap.app.backend.FloatingPickerService
import com.autotap.app.backend.FlowRunner
import com.autotap.app.backend.LiveUpdateNotifier
import com.autotap.app.backend.PickerBridge
import com.autotap.app.backend.RootAutomationBackend
import com.autotap.app.backend.ShizukuAutomationBackend
import com.autotap.app.data.FlowCodec
import com.autotap.app.data.FlowExportBundle
import com.autotap.app.data.FlowRepository
import com.autotap.app.model.BackendStatus
import com.autotap.app.model.ExecutionMode
import com.autotap.app.model.FlowStep
import com.autotap.app.model.InstalledApp
import com.autotap.app.model.LogEntry
import com.autotap.app.model.LogLevel
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.model.StepType
import com.autotap.app.model.TaskFlow
import com.autotap.app.model.label
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MainUiState(
    val mode: ExecutionMode = ExecutionMode.SHIZUKU,
    val backendStatus: BackendStatus = BackendStatus(ready = false, detail = ""),
    val flows: List<TaskFlow> = emptyList(),
    val selectedFlowId: String = "",
    val running: Boolean = false,
    val activeStepIndex: Int? = null,
    val logs: List<LogEntry> = emptyList(),
    val overlayActive: Boolean = false,
    val watcherConfig: PopupWatcherConfig = PopupWatcherConfig(),
    val installedApps: List<InstalledApp> = emptyList(),
) {
    val selectedFlow: TaskFlow?
        get() = flows.firstOrNull { it.id == selectedFlowId } ?: flows.firstOrNull()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FlowRepository(application)
    private val appContext: Application get() = getApplication()
    private val accessibilityBackend = AccessibilityAutomationBackend(application)
    private val shizukuBackend = ShizukuAutomationBackend(application)
    private val rootBackend = RootAutomationBackend(application)
    private val liveUpdateNotifier = LiveUpdateNotifier(application)

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val _uiState = MutableStateFlow(
        run {
            val flows = repository.loadFlows()
            MainUiState(
                mode = repository.loadMode(),
                backendStatus = BackendStatus(
                    ready = false,
                    detail = application.getString(R.string.status_detecting),
                ),
                flows = flows,
                selectedFlowId = flows.firstOrNull()?.id.orEmpty(),
                watcherConfig = repository.loadWatcherConfig(),
            )
        }
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var runJob: Job? = null

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
        if (requestCode == ShizukuAutomationBackend.SHIZUKU_REQUEST_CODE) {
            refreshBackendStatus()
        }
    }

    private val shizukuBinderListener = Shizuku.OnBinderReceivedListener {
        refreshBackendStatus()
    }

    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        refreshBackendStatus()
    }

    init {
        PickerBridge.activeMode = _uiState.value.mode
        try {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListener(shizukuBinderListener)
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        } catch (_: Throwable) {
            // Ignore when Shizuku isn't installed on the device.
        }
        // Clean up any stale privileged UiAutomation process left by a killed session on startup.
        viewModelScope.launch {
            if (_uiState.value.mode != ExecutionMode.SHIZUKU) {
                shizukuBackend.cleanupStaleProcess()
            }
            if (_uiState.value.mode != ExecutionMode.ROOT) {
                rootBackend.releaseUiSlot()
            }
            refreshBackendStatus()
        }
        viewModelScope.launch {
            PickerBridge.overlayActive.collect { active ->
                _uiState.update { it.copy(overlayActive = active) }
            }
        }
        viewModelScope.launch {
            PickerBridge.pickedNode.collect { node ->
                val label = node.text.ifBlank { node.contentDesc }.trim()
                if (label.isNotEmpty()) {
                    addStep(
                        FlowStep(
                            type = StepType.CLICK_TEXT,
                            target = label,
                            exactMatch = false,
                            timeoutMs = 8000L,
                            maxScrolls = 4,
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            PickerBridge.logs.collect { (level, msg) ->
                appendLog(level, msg)
            }
        }
        loadInstalledApps()
    }

    override fun onCleared() {
        try {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderListener)
            Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
        } catch (_: Throwable) {
        }
        shizukuBackend.release()
        rootBackend.release()
        super.onCleared()
    }

    private fun currentBackend(mode: ExecutionMode = _uiState.value.mode): AutomationBackend = when (mode) {
        ExecutionMode.ACCESSIBILITY -> accessibilityBackend
        ExecutionMode.SHIZUKU -> shizukuBackend
        ExecutionMode.ROOT -> rootBackend
    }

    fun selectMode(mode: ExecutionMode) {
        val previousMode = _uiState.value.mode
        repository.saveMode(mode)
        PickerBridge.activeMode = mode
        val modeLabel = mode.label(appContext)
        _uiState.update {
            it.copy(
                mode = mode,
                backendStatus = BackendStatus(
                    ready = false,
                    detail = appContext.getString(R.string.status_checking, modeLabel),
                ),
            )
        }
        appendLog(LogLevel.INFO, appContext.getString(R.string.log_mode_switched, modeLabel))
        viewModelScope.launch {
            // Android only allows one global UiAutomation connection at a time.
            if (previousMode != mode) {
                when (previousMode) {
                    ExecutionMode.SHIZUKU -> shizukuBackend.releaseUiSlot()
                    ExecutionMode.ROOT -> rootBackend.releaseUiSlot()
                    ExecutionMode.ACCESSIBILITY -> Unit
                }
            }
            val status = currentBackend(mode).checkStatus()
            _uiState.update { state ->
                if (state.mode == mode) state.copy(backendStatus = status) else state
            }
        }
    }

    fun refreshBackendStatus() {
        val mode = _uiState.value.mode
        viewModelScope.launch {
            val status = currentBackend(mode).checkStatus()
            _uiState.update { state ->
                if (state.mode == mode) state.copy(backendStatus = status) else state
            }
        }
    }

    fun handleSetupAction() {
        when (_uiState.value.mode) {
            ExecutionMode.ACCESSIBILITY -> {
                accessibilityBackend.openAccessibilitySettings()
            }
            ExecutionMode.SHIZUKU -> {
                val requested = shizukuBackend.requestPermission()
                if (!requested) {
                    appendLog(LogLevel.WARN, appContext.getString(R.string.log_shizuku_start_hint))
                }
                refreshBackendStatus()
            }
            ExecutionMode.ROOT -> {
                refreshBackendStatus()
            }
        }
    }

    fun selectFlow(flowId: String) {
        _uiState.update { it.copy(selectedFlowId = flowId) }
    }

    fun addFlow(name: String) {
        val trimmed = name.trim().ifBlank { appContext.getString(R.string.default_new_flow_name) }
        val flow = TaskFlow(
            name = trimmed,
            steps = listOf(
                FlowStep(type = StepType.OPEN_APP, target = "com.android.settings"),
            ),
        )
        updateFlows(_uiState.value.flows + flow, selectedId = flow.id)
    }

    fun duplicateSelectedFlow() {
        val current = _uiState.value.selectedFlow ?: return
        val existingNames = _uiState.value.flows.map { it.name }.toSet()
        val suffix = appContext.getString(R.string.default_copy_suffix)
        var candidate = "${current.name} $suffix"
        var index = 2
        while (candidate in existingNames) {
            candidate = "${current.name} $suffix $index"
            index++
        }
        val copiedSteps = current.steps.map { it.copy(id = java.util.UUID.randomUUID().toString()) }
        val copied = TaskFlow(name = candidate, steps = copiedSteps)
        updateFlows(_uiState.value.flows + copied, selectedId = copied.id)
        appendLog(LogLevel.INFO, appContext.getString(R.string.log_flow_duplicated, candidate))
    }

    fun renameSelectedFlow(newName: String) {
        val current = _uiState.value.selectedFlow ?: return
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        replaceFlow(current.copy(name = trimmed))
        appendLog(LogLevel.INFO, appContext.getString(R.string.log_flow_renamed, trimmed))
    }

    fun deleteSelectedFlow() {
        val state = _uiState.value
        if (state.flows.size <= 1) {
            appendLog(LogLevel.WARN, appContext.getString(R.string.log_flow_keep_one))
            return
        }
        val remaining = state.flows.filterNot { it.id == state.selectedFlowId }
        updateFlows(remaining, selectedId = remaining.first().id)
    }

    fun addStep(step: FlowStep) {
        val flow = _uiState.value.selectedFlow ?: return
        val updated = flow.copy(steps = flow.steps + step)
        replaceFlow(updated)
    }

    fun updateStep(step: FlowStep) {
        val flow = _uiState.value.selectedFlow ?: return
        val updated = flow.copy(steps = flow.steps.map { if (it.id == step.id) step else it })
        replaceFlow(updated)
    }

    fun deleteStep(stepId: String) {
        val flow = _uiState.value.selectedFlow ?: return
        val updated = flow.copy(steps = flow.steps.filterNot { it.id == stepId })
        replaceFlow(updated)
    }

    fun moveStep(index: Int, delta: Int) {
        val flow = _uiState.value.selectedFlow ?: return
        val targetIndex = index + delta
        if (index !in flow.steps.indices || targetIndex !in flow.steps.indices) return
        val mutable = flow.steps.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(targetIndex, item)
        replaceFlow(flow.copy(steps = mutable))
    }

    fun updateWatcherConfig(config: PopupWatcherConfig) {
        val cleaned = config.copy(
            dismissTexts = config.dismissTexts.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            maxTriggersPerStep = config.maxTriggersPerStep.coerceIn(1, 10),
        )
        repository.saveWatcherConfig(cleaned)
        _uiState.update { it.copy(watcherConfig = cleaned) }
        appendLog(
            LogLevel.INFO,
            if (cleaned.enabled) {
                appContext.getString(R.string.log_watcher_enabled, cleaned.dismissTexts.size)
            } else {
                appContext.getString(R.string.log_watcher_disabled)
            },
        )
    }

    fun exportFlowsJson(singleFlow: Boolean, includeWatcher: Boolean): String {
        val state = _uiState.value
        val flowsToExport = if (singleFlow) {
            listOfNotNull(state.selectedFlow)
        } else {
            state.flows
        }
        val watcher = if (includeWatcher) state.watcherConfig else null
        return FlowCodec.encode(flows = flowsToExport, watcher = watcher)
    }

    fun suggestedExportFileName(singleFlow: Boolean): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())
        if (!singleFlow) return "autotap_backup_$stamp.json"
        val rawName = _uiState.value.selectedFlow?.name.orEmpty()
        val safeName = rawName.replace(Regex("""[\\/:*?"<>|\s]+"""), "_").trim('_').take(24)
        return "autotap_${safeName.ifBlank { "flow" }}_$stamp.json"
    }

    fun parseImportBundle(rawJson: String): Result<FlowExportBundle> {
        return FlowCodec.decodeImport(rawJson)
    }

    fun applyImportBundle(
        bundle: FlowExportBundle,
        replaceAll: Boolean,
        applyWatcher: Boolean,
    ) {
        val currentFlows = _uiState.value.flows
        val existingNames = currentFlows.map { it.name }.toMutableSet()
        val normalizedIncoming = bundle.flows.map { flow ->
            if (replaceAll) {
                flow
            } else {
                val candidate = if (flow.name !in existingNames) {
                    flow.name
                } else {
                    var n = 2
                    while ("${flow.name} ($n)" in existingNames) n++
                    "${flow.name} ($n)"
                }
                existingNames.add(candidate)
                flow.copy(name = candidate)
            }
        }

        val nextFlows = if (replaceAll) normalizedIncoming else currentFlows + normalizedIncoming
        val nextSelected = normalizedIncoming.firstOrNull()?.id ?: nextFlows.firstOrNull()?.id.orEmpty()
        updateFlows(nextFlows, selectedId = nextSelected)

        val watcherApplied = applyWatcher && bundle.watcher != null
        if (watcherApplied) {
            repository.saveWatcherConfig(bundle.watcher)
            _uiState.update { it.copy(watcherConfig = bundle.watcher) }
        }

        val baseText = if (replaceAll) {
            appContext.getString(R.string.log_import_replaced, normalizedIncoming.size)
        } else {
            appContext.getString(R.string.log_import_appended, normalizedIncoming.size)
        }
        val watcherText = if (watcherApplied) appContext.getString(R.string.log_import_watcher_suffix) else ""
        appendLog(LogLevel.SUCCESS, "$baseText$watcherText")
    }

    private fun replaceFlow(updated: TaskFlow) {
        val list = _uiState.value.flows.map { if (it.id == updated.id) updated else it }
        updateFlows(list, selectedId = updated.id)
    }

    private fun updateFlows(list: List<TaskFlow>, selectedId: String) {
        repository.saveFlows(list)
        _uiState.update { it.copy(flows = list, selectedFlowId = selectedId) }
    }

    fun runSelectedFlow() {
        if (_uiState.value.running) return
        val flow = _uiState.value.selectedFlow ?: return
        if (flow.steps.isEmpty()) {
            appendLog(LogLevel.WARN, appContext.getString(R.string.log_flow_empty_steps))
            return
        }
        val backend = currentBackend()
        runJob = viewModelScope.launch {
            _uiState.update { it.copy(running = true, activeStepIndex = null) }
            val runner = FlowRunner(
                context = appContext,
                onLog = { level, message -> appendLog(level, message) },
                onStepChanged = { idx -> _uiState.update { it.copy(activeStepIndex = idx) } },
                onStepNotification = { idx, total, label ->
                    liveUpdateNotifier.updateStep(
                        flowName = flow.name,
                        stepIndex = idx,
                        totalSteps = total,
                        stepLabel = label,
                    )
                },
                watcherConfig = _uiState.value.watcherConfig,
            )
            val success = try {
                runner.run(flow, backend)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                liveUpdateNotifier.cancel()
                throw ce
            }
            liveUpdateNotifier.finish(
                flowName = flow.name,
                success = success,
                totalSteps = flow.steps.size,
                detail = runner.lastFailureReason,
            )
            _uiState.update { it.copy(running = false, activeStepIndex = null) }
        }
    }

    fun stopFlow() {
        runJob?.cancel()
        runJob = null
        liveUpdateNotifier.cancel()
        _uiState.update { it.copy(running = false, activeStepIndex = null) }
    }

    fun startFloatingPicker() {
        PickerBridge.activeMode = _uiState.value.mode
        FloatingPickerService.start(getApplication())
        appendLog(LogLevel.INFO, appContext.getString(R.string.log_picker_started))
    }

    fun stopFloatingPicker() {
        FloatingPickerService.stop(getApplication())
        appendLog(LogLevel.INFO, appContext.getString(R.string.log_picker_stopped))
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
    }

    fun appendLog(level: LogLevel, message: String) {
        val entry = LogEntry(
            time = timeFormat.format(Date()),
            level = level,
            message = message,
        )
        _uiState.update { state ->
            state.copy(logs = (state.logs + entry).takeLast(120))
        }
    }

    private fun loadInstalledApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                val pm = getApplication<Application>().packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val list = pm.queryIntentActivities(intent, 0)
                    .mapNotNull { info ->
                        val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                        val label = info.loadLabel(pm).toString().ifBlank { pkg }
                        InstalledApp(label = label, packageName = pkg)
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase(Locale.getDefault()) }
                list
            }
            _uiState.update { it.copy(installedApps = apps) }
        }
    }
}
