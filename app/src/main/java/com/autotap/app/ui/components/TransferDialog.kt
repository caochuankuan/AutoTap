package com.autotap.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.autotap.app.R
import com.autotap.app.data.FlowExportBundle
import com.autotap.app.ui.theme.AmberAccent
import com.autotap.app.ui.theme.AmberContainer
import com.autotap.app.ui.theme.BorderHairline
import com.autotap.app.ui.theme.DangerContainer
import com.autotap.app.ui.theme.DangerRed
import com.autotap.app.ui.theme.SurfaceSubtle
import com.autotap.app.ui.theme.TealOnContainer
import com.autotap.app.ui.theme.TealPrimary
import com.autotap.app.ui.theme.TealSoft
import com.autotap.app.ui.theme.TextPrimary
import com.autotap.app.ui.theme.TextSecondary
import com.autotap.app.ui.theme.TextTertiary

enum class TransferTab { EXPORT, IMPORT }
enum class ExportScope { CURRENT, ALL }

@Composable
fun TransferDialog(
    currentFlowName: String,
    totalFlowCount: Int,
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
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(TransferTab.EXPORT) }
    var exportScope by remember { mutableStateOf(ExportScope.CURRENT) }
    var includeWatcher by remember { mutableStateOf(false) }

    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf("") }
    var replaceAll by remember { mutableStateOf(false) }
    var parsedBundle by remember { mutableStateOf<FlowExportBundle?>(null) }
    var applyWatcher by remember { mutableStateOf(true) }

    val invalidJsonMsg = stringResource(R.string.transfer_invalid_json)
    val clipboardEmptyMsg = stringResource(R.string.transfer_clipboard_empty)
    val context = LocalContext.current

    LaunchedEffect(pendingImportText) {
        val incoming = pendingImportText ?: return@LaunchedEffect
        tab = TransferTab.IMPORT
        importText = incoming
        val res = onParseImport(incoming)
        if (res.isSuccess) {
            parsedBundle = res.getOrNull()
            importError = ""
            applyWatcher = false
        } else {
            parsedBundle = null
            importError = res.exceptionOrNull()?.message ?: invalidJsonMsg
        }
        onClearPendingImport()
    }

    val isSingle = exportScope == ExportScope.CURRENT
    val exportLabel = stringResource(R.string.transfer_tab_export)
    val importLabel = stringResource(R.string.transfer_tab_import)
    val currentLabel = stringResource(R.string.transfer_scope_current)
    val allLabel = stringResource(R.string.transfer_scope_all, totalFlowCount)

    val tabOptions = remember(exportLabel, importLabel) {
        listOf(
            SegmentOption(TransferTab.EXPORT, exportLabel, accent = TealPrimary),
            SegmentOption(TransferTab.IMPORT, importLabel, accent = TealPrimary),
        )
    }
    val scopeOptions = remember(currentLabel, allLabel) {
        listOf(
            SegmentOption(ExportScope.CURRENT, currentLabel, accent = TealPrimary),
            SegmentOption(ExportScope.ALL, allLabel, accent = TealPrimary),
        )
    }

    StyledModalDialog(
        title = stringResource(R.string.transfer_title),
        subtitle = stringResource(
            if (tab == TransferTab.EXPORT) R.string.transfer_subtitle_export else R.string.transfer_subtitle_import
        ),
        icon = Icons.Outlined.ImportExport,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
            val preview = parsedBundle
            if (tab == TransferTab.IMPORT && preview != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryActionButton(
                        text = stringResource(R.string.action_cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                    )
                    PrimaryActionButton(
                        text = stringResource(
                            if (replaceAll) R.string.transfer_confirm_replace else R.string.transfer_confirm_append
                        ),
                        icon = Icons.Outlined.Check,
                        onClick = {
                            onConfirmImport(preview, replaceAll, applyWatcher && preview.watcher != null)
                        },
                        modifier = Modifier.weight(1.4f),
                        height = 40.dp,
                    )
                }
            } else {
                SecondaryActionButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    height = 40.dp,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SegmentedTrack(
                options = tabOptions,
                selected = tab,
                onSelect = { tab = it },
                itemHeight = 36.dp,
            )

            if (tab == TransferTab.EXPORT) {
                SegmentedTrack(
                    options = scopeOptions,
                    selected = exportScope,
                    onSelect = { next ->
                        exportScope = next
                        includeWatcher = next == ExportScope.ALL
                    },
                    itemHeight = 36.dp,
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceSubtle.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .border(1.dp, BorderHairline, RoundedCornerShape(7.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (isSingle) {
                            stringResource(R.string.transfer_export_summary_single, currentFlowName)
                        } else {
                            stringResource(R.string.transfer_export_summary_all, totalFlowCount)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary,
                    )
                    Text(
                        text = stringResource(
                            if (includeWatcher) R.string.transfer_export_with_watcher else R.string.transfer_export_no_watcher
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                StyledToggleRow(
                    label = stringResource(R.string.transfer_include_watcher),
                    checked = includeWatcher,
                    onCheckedChange = { includeWatcher = it },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = stringResource(R.string.transfer_copy_json),
                        icon = Icons.Outlined.ContentCopy,
                        onClick = { onCopyJson(onBuildExportJson(isSingle, includeWatcher)) },
                        modifier = Modifier.weight(1f),
                        height = 42.dp,
                    )
                    SecondaryActionButton(
                        text = stringResource(R.string.transfer_share),
                        icon = Icons.Outlined.Share,
                        onClick = { onShareJson(onBuildExportJson(isSingle, includeWatcher), isSingle) },
                        modifier = Modifier.weight(1f),
                        height = 42.dp,
                    )
                }
                PrimaryActionButton(
                    text = stringResource(R.string.transfer_export_file),
                    icon = Icons.Outlined.SaveAlt,
                    onClick = { onRequestExportFile(onBuildExportJson(isSingle, includeWatcher), isSingle) },
                    modifier = Modifier.fillMaxWidth(),
                    height = 42.dp,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SecondaryActionButton(
                        text = stringResource(R.string.transfer_pick_file),
                        icon = Icons.Outlined.FileOpen,
                        onClick = onRequestImportFile,
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                    )
                    SecondaryActionButton(
                        text = stringResource(R.string.transfer_paste_clipboard),
                        icon = Icons.Outlined.ContentPaste,
                        onClick = {
                            val pasted = onReadClipboard()
                            importText = pasted
                            val res = onParseImport(pasted)
                            if (res.isSuccess) {
                                parsedBundle = res.getOrNull()
                                importError = ""
                                applyWatcher = false
                            } else {
                                parsedBundle = null
                                importError = res.exceptionOrNull()?.message ?: clipboardEmptyMsg
                            }
                        },
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.transfer_json_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    BasicTextField(
                        value = importText,
                        onValueChange = { next ->
                            importText = next
                            parsedBundle = null
                            importError = ""
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            color = TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                        ),
                        cursorBrush = SolidColor(TealPrimary),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 100.dp, max = 160.dp)
                                    .background(SurfaceSubtle.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                                    .border(1.dp, BorderHairline, RoundedCornerShape(7.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                if (importText.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.transfer_json_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextTertiary,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                }

                if (parsedBundle == null) {
                    PrimaryActionButton(
                        text = stringResource(R.string.transfer_parse_preview),
                        onClick = {
                            val res = onParseImport(importText)
                            if (res.isSuccess) {
                                parsedBundle = res.getOrNull()
                                importError = ""
                                applyWatcher = false
                            } else {
                                parsedBundle = null
                                importError = res.exceptionOrNull()?.message ?: invalidJsonMsg
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        height = 40.dp,
                    )
                }

                if (importError.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DangerContainer, RoundedCornerShape(7.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(
                            text = importError,
                            style = MaterialTheme.typography.bodySmall,
                            color = DangerRed,
                        )
                    }
                }

                val bundle = parsedBundle
                if (bundle != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TealSoft, RoundedCornerShape(7.dp))
                            .border(1.dp, TealPrimary.copy(alpha = 0.25f), RoundedCornerShape(7.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.transfer_parsed_count, bundle.flows.size),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = TealOnContainer,
                        )
                        val itemsSummary = bundle.flows.joinToString(", ") { flow ->
                            context.getString(R.string.transfer_parsed_item, flow.name, flow.steps.size)
                        }
                        Text(
                            text = itemsSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = TealOnContainer,
                        )
                    }
                    StyledToggleRow(
                        label = stringResource(R.string.transfer_replace_all),
                        checked = replaceAll,
                        onCheckedChange = { replaceAll = it },
                    )
                    if (bundle.watcher != null) {
                        StyledToggleRow(
                            label = stringResource(R.string.transfer_apply_watcher, bundle.watcher.dismissTexts.size),
                            checked = applyWatcher,
                            onCheckedChange = { applyWatcher = it },
                        )
                    }
                    if (replaceAll) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AmberContainer.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.transfer_replace_warning),
                                style = MaterialTheme.typography.bodySmall,
                                color = AmberAccent,
                            )
                        }
                    }
                }
            }
        }
    }
}
