package com.autotap.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.autotap.app.R
import com.autotap.app.model.PopupWatcherConfig
import com.autotap.app.ui.theme.BorderHairline
import com.autotap.app.ui.theme.SurfaceSubtle
import com.autotap.app.ui.theme.TealPrimary
import com.autotap.app.ui.theme.TealSoft
import com.autotap.app.ui.theme.TextPrimary
import com.autotap.app.ui.theme.TextSecondary
import com.autotap.app.ui.theme.TextTertiary

@Composable
fun NewFlowDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }

    StyledModalDialog(
        title = stringResource(R.string.dialog_new_flow_title),
        icon = Icons.AutoMirrored.Outlined.PlaylistAdd,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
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
                    text = stringResource(R.string.action_create),
                    icon = Icons.Outlined.Check,
                    onClick = { onCreate(name) },
                    modifier = Modifier.weight(1.3f),
                    height = 40.dp,
                )
            }
        },
    ) {
        StyledTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.dialog_flow_name_label),
            placeholder = stringResource(R.string.dialog_flow_name_hint),
        )
    }
}

@Composable
fun RenameFlowDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
) {
    var name by remember(currentName) { mutableStateOf(currentName) }

    StyledModalDialog(
        title = stringResource(R.string.dialog_rename_flow_title),
        icon = Icons.Outlined.DriveFileRenameOutline,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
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
                    text = stringResource(R.string.action_save),
                    icon = Icons.Outlined.Check,
                    enabled = name.isNotBlank(),
                    onClick = { onRename(name) },
                    modifier = Modifier.weight(1.3f),
                    height = 40.dp,
                )
            }
        },
    ) {
        StyledTextField(
            value = name,
            onValueChange = { name = it },
            label = stringResource(R.string.dialog_flow_name_label),
            placeholder = stringResource(R.string.dialog_flow_name_hint),
        )
    }
}

@Composable
fun PopupWatcherDialog(
    config: PopupWatcherConfig,
    onDismiss: () -> Unit,
    onSave: (PopupWatcherConfig) -> Unit,
) {
    var enabled by remember(config) { mutableStateOf(config.enabled) }
    var maxTriggers by remember(config) { mutableStateOf(config.maxTriggersPerStep.toString()) }
    var rawTexts by remember(config) { mutableStateOf(config.dismissTexts.joinToString("\n")) }

    StyledModalDialog(
        title = stringResource(R.string.watcher_title),
        subtitle = stringResource(R.string.watcher_subtitle),
        icon = Icons.Outlined.Shield,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.action_reset_default),
                    onClick = {
                        rawTexts = PopupWatcherConfig.DEFAULT_DISMISS_TEXTS.joinToString("\n")
                        maxTriggers = "3"
                        enabled = true
                    },
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                )
                PrimaryActionButton(
                    text = stringResource(R.string.action_save),
                    icon = Icons.Outlined.Check,
                    onClick = {
                        val list = rawTexts
                            .split('\n', ',', '\uFF0C')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinct()
                        onSave(
                            PopupWatcherConfig(
                                enabled = enabled,
                                dismissTexts = list,
                                maxTriggersPerStep = maxTriggers.toIntOrNull()?.coerceIn(1, 10) ?: 3,
                            )
                        )
                    },
                    modifier = Modifier.weight(1.2f),
                    height = 40.dp,
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StyledToggleRow(
                label = stringResource(R.string.watcher_enable),
                checked = enabled,
                onCheckedChange = { enabled = it },
            )
            StyledTextField(
                value = maxTriggers,
                onValueChange = { maxTriggers = it.filter(Char::isDigit) },
                label = stringResource(R.string.watcher_max_triggers),
                placeholder = "3",
                monospace = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Column {
                Text(
                    text = stringResource(R.string.watcher_keywords_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                BasicTextField(
                    value = rawTexts,
                    onValueChange = { rawTexts = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                    cursorBrush = SolidColor(TealPrimary),
                    decorationBox = { inner ->
                        Spacer(Modifier.height(0.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 200.dp)
                                .background(SurfaceSubtle.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                                .border(1.dp, BorderHairline, RoundedCornerShape(7.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            if (rawTexts.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.watcher_keywords_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextTertiary,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun AboutGuideDialog(
    onDismiss: () -> Unit,
) {
    StyledModalDialog(
        title = stringResource(R.string.about_title),
        subtitle = stringResource(R.string.about_subtitle),
        icon = Icons.Outlined.Info,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
            PrimaryActionButton(
                text = stringResource(R.string.action_got_it),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                height = 40.dp,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GuideBlock(stringResource(R.string.guide_1_title), stringResource(R.string.guide_1_body))
            GuideBlock(stringResource(R.string.guide_2_title), stringResource(R.string.guide_2_body))
            GuideBlock(stringResource(R.string.guide_3_title), stringResource(R.string.guide_3_body))
            GuideBlock(stringResource(R.string.guide_4_title), stringResource(R.string.guide_4_body))
            GuideBlock(stringResource(R.string.guide_5_title), stringResource(R.string.guide_5_body))
            GuideBlock(stringResource(R.string.guide_6_title), stringResource(R.string.guide_6_body))
            GuideBlock(stringResource(R.string.guide_7_title), stringResource(R.string.guide_7_body))
        }
    }
}

@Composable
private fun GuideBlock(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceSubtle.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .border(1.dp, BorderHairline, RoundedCornerShape(7.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}
