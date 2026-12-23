package com.autotap.app.ui.components

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AdsClick
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.autotap.app.R
import com.autotap.app.model.AppActivityInfo
import com.autotap.app.model.FlowStep
import com.autotap.app.model.InstalledApp
import com.autotap.app.model.LaunchTarget
import com.autotap.app.model.StepType
import com.autotap.app.model.SwipeDirection
import com.autotap.app.model.label
import com.autotap.app.model.shortLabel
import com.autotap.app.ui.theme.AmberAccent
import com.autotap.app.ui.theme.AmberContainer
import com.autotap.app.ui.theme.BorderHairline
import com.autotap.app.ui.theme.StepBack
import com.autotap.app.ui.theme.StepBackSoft
import com.autotap.app.ui.theme.StepClick
import com.autotap.app.ui.theme.StepClickSoft
import com.autotap.app.ui.theme.StepOpen
import com.autotap.app.ui.theme.StepOpenSoft
import com.autotap.app.ui.theme.StepWait
import com.autotap.app.ui.theme.StepWaitSoft
import com.autotap.app.ui.theme.SurfaceCard
import com.autotap.app.ui.theme.SurfaceSubtle
import com.autotap.app.ui.theme.TealPrimary
import com.autotap.app.ui.theme.TealSoft
import com.autotap.app.ui.theme.TextPrimary
import com.autotap.app.ui.theme.TextSecondary
import com.autotap.app.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

fun stepAccent(type: StepType): Pair<Color, Color> = when (type) {
    StepType.OPEN_APP -> StepOpen to StepOpenSoft
    StepType.CLICK_TEXT -> StepClick to StepClickSoft
    StepType.INPUT_TEXT -> StepOpen to StepOpenSoft
    StepType.SWIPE -> StepWait to StepWaitSoft
    StepType.TAP_POINT -> StepClick to StepClickSoft
    StepType.WAIT -> StepWait to StepWaitSoft
    StepType.BACK -> StepBack to StepBackSoft
}

fun stepIcon(type: StepType) = when (type) {
    StepType.OPEN_APP -> Icons.AutoMirrored.Outlined.Launch
    StepType.CLICK_TEXT -> Icons.Outlined.TouchApp
    StepType.INPUT_TEXT -> Icons.Outlined.Keyboard
    StepType.SWIPE -> Icons.Outlined.Swipe
    StepType.TAP_POINT -> Icons.Outlined.AdsClick
    StepType.WAIT -> Icons.Outlined.Timer
    StepType.BACK -> Icons.AutoMirrored.Outlined.ArrowBack
}

@Composable
fun StepEditorDialog(
    initial: FlowStep?,
    installedApps: List<InstalledApp>,
    onDismiss: () -> Unit,
    onSave: (FlowStep) -> Unit,
) {
    val context = LocalContext.current
    var type by remember(initial) { mutableStateOf(initial?.type ?: StepType.CLICK_TEXT) }
    var target by remember(initial) { mutableStateOf(initial?.target.orEmpty()) }
    var exactMatch by remember(initial) { mutableStateOf(initial?.exactMatch ?: false) }
    var optional by remember(initial) { mutableStateOf(initial?.optional ?: false) }
    var maxScrolls by remember(initial) { mutableStateOf((initial?.maxScrolls ?: 5).toString()) }
    var timeoutMs by remember(initial) { mutableStateOf((initial?.timeoutMs ?: 8000L).toString()) }
    var waitMs by remember(initial) { mutableStateOf((initial?.waitMs ?: 800L).toString()) }
    var clearBeforeInput by remember(initial) { mutableStateOf(initial?.clearBeforeInput ?: false) }
    var swipeDirection by remember(initial) { mutableStateOf(initial?.swipeDirection ?: SwipeDirection.UP) }
    var swipeDurationMs by remember(initial) { mutableStateOf((initial?.swipeDurationMs ?: 380L).toString()) }
    var tapX by remember(initial) { mutableStateOf((initial?.tapX ?: 0).toString()) }
    var tapY by remember(initial) { mutableStateOf((initial?.tapY ?: 0).toString()) }
    var showAppPicker by remember { mutableStateOf(false) }
    var activityPickerPackage by remember { mutableStateOf<String?>(null) }

    if (showAppPicker) {
        AppPickerDialog(
            apps = installedApps,
            onDismiss = { showAppPicker = false },
            onPick = {
                target = it.packageName
                showAppPicker = false
            },
            onPickActivity = { app ->
                showAppPicker = false
                activityPickerPackage = app.packageName
            },
        )
    }

    val currentPickerPkg = activityPickerPackage
    if (currentPickerPkg != null) {
        ActivityPickerDialog(
            packageName = currentPickerPkg,
            packageManager = context.packageManager,
            onDismiss = { activityPickerPackage = null },
            onPick = { pkg, activity ->
                target = if (activity == null) pkg else "$pkg/$activity"
                activityPickerPackage = null
            },
        )
    }

    val (accent, accentBg) = stepAccent(type)
    val directionOptions = remember(context) {
        SwipeDirection.entries.map { dir ->
            SegmentOption(dir, dir.label(context), accent = StepWait)
        }
    }

    StyledModalDialog(
        title = stringResource(if (initial == null) R.string.editor_title_add else R.string.editor_title_edit),
        subtitle = type.label(context),
        icon = stepIcon(type),
        iconTint = accent,
        iconBg = accentBg,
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
                    onClick = {
                        onSave(
                            FlowStep(
                                id = initial?.id ?: UUID.randomUUID().toString(),
                                type = type,
                                target = if (type == StepType.INPUT_TEXT) target else target.trim(),
                                exactMatch = exactMatch,
                                optional = optional,
                                maxScrolls = maxScrolls.toIntOrNull()?.coerceIn(0, 20) ?: 5,
                                timeoutMs = timeoutMs.toLongOrNull()?.coerceIn(1500L, 30_000L) ?: 8000L,
                                waitMs = waitMs.toLongOrNull()?.coerceIn(100L, 60_000L) ?: 800L,
                                clearBeforeInput = clearBeforeInput,
                                swipeDirection = swipeDirection,
                                swipeDurationMs = swipeDurationMs.toLongOrNull()?.coerceIn(100L, 3000L) ?: 380L,
                                tapX = tapX.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                                tapY = tapY.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                            )
                        )
                    },
                    modifier = Modifier.weight(1.3f),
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
            // Horizontally scrollable chip strip so 7 step types stay compact and readable.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StepType.entries.forEach { item ->
                    val selected = type == item
                    val (itemAccent, itemSoft) = stepAccent(item)
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { type = item },
                        shape = RoundedCornerShape(7.dp),
                        color = if (selected) itemSoft else SurfaceSubtle,
                        border = BorderStroke(
                            1.dp,
                            if (selected) itemAccent.copy(alpha = 0.45f) else BorderHairline,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = stepIcon(item),
                                contentDescription = null,
                                tint = if (selected) itemAccent else TextSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = item.shortLabel(context),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) itemAccent else TextSecondary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            when (type) {
                StepType.OPEN_APP -> {
                    StyledTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = stringResource(R.string.editor_label_component),
                        placeholder = stringResource(R.string.editor_hint_component),
                        monospace = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { showAppPicker = true },
                            shape = RoundedCornerShape(7.dp),
                            color = StepOpenSoft,
                            border = BorderStroke(1.dp, StepOpen.copy(alpha = 0.25f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Apps,
                                    contentDescription = null,
                                    tint = StepOpen,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.editor_btn_pick_app),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StepOpen,
                                    maxLines = 1,
                                )
                            }
                        }
                        val parsedPkg = LaunchTarget.parse(target)?.packageName
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(enabled = !parsedPkg.isNullOrBlank()) {
                                    activityPickerPackage = parsedPkg
                                },
                            shape = RoundedCornerShape(7.dp),
                            color = if (!parsedPkg.isNullOrBlank()) TealSoft else SurfaceSubtle,
                            border = BorderStroke(
                                1.dp,
                                if (!parsedPkg.isNullOrBlank()) TealPrimary.copy(alpha = 0.25f) else BorderHairline,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.List,
                                    contentDescription = null,
                                    tint = if (!parsedPkg.isNullOrBlank()) TealPrimary else TextTertiary,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.editor_btn_pick_activity),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (!parsedPkg.isNullOrBlank()) TealPrimary else TextTertiary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                StepType.CLICK_TEXT -> {
                    StyledTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = stringResource(R.string.editor_label_target_text),
                        placeholder = stringResource(R.string.editor_hint_target_text),
                    )
                    StyledToggleRow(
                        label = stringResource(R.string.editor_toggle_exact),
                        checked = exactMatch,
                        onCheckedChange = { exactMatch = it },
                    )
                    StyledToggleRow(
                        label = stringResource(R.string.editor_toggle_optional),
                        checked = optional,
                        onCheckedChange = { optional = it },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StyledTextField(
                            value = maxScrolls,
                            onValueChange = { maxScrolls = it.filter(Char::isDigit) },
                            label = stringResource(R.string.editor_label_max_scrolls),
                            placeholder = "5",
                            monospace = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        StyledTextField(
                            value = timeoutMs,
                            onValueChange = { timeoutMs = it.filter(Char::isDigit) },
                            label = stringResource(R.string.editor_label_timeout),
                            placeholder = "8000",
                            monospace = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StepType.INPUT_TEXT -> {
                    StyledTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = stringResource(R.string.editor_label_input_text),
                        placeholder = stringResource(R.string.editor_hint_input_text),
                    )
                    StyledToggleRow(
                        label = stringResource(R.string.editor_toggle_clear_before),
                        checked = clearBeforeInput,
                        onCheckedChange = { clearBeforeInput = it },
                    )
                    Text(
                        text = stringResource(R.string.editor_input_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                StepType.SWIPE -> {
                    Text(
                        text = stringResource(R.string.editor_label_swipe_dir),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    SegmentedTrack(
                        options = directionOptions,
                        selected = swipeDirection,
                        onSelect = { swipeDirection = it },
                        itemHeight = 36.dp,
                    )
                    StyledTextField(
                        value = swipeDurationMs,
                        onValueChange = { swipeDurationMs = it.filter(Char::isDigit) },
                        label = stringResource(R.string.editor_label_duration),
                        placeholder = "380",
                        monospace = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }

                StepType.TAP_POINT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        StyledTextField(
                            value = tapX,
                            onValueChange = { tapX = it.filter(Char::isDigit) },
                            label = stringResource(R.string.editor_label_tap_x),
                            placeholder = "540",
                            monospace = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        StyledTextField(
                            value = tapY,
                            onValueChange = { tapY = it.filter(Char::isDigit) },
                            label = stringResource(R.string.editor_label_tap_y),
                            placeholder = "1200",
                            monospace = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.editor_tap_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }

                StepType.WAIT -> {
                    StyledTextField(
                        value = waitMs,
                        onValueChange = { waitMs = it.filter(Char::isDigit) },
                        label = stringResource(R.string.editor_label_wait_ms),
                        placeholder = "800",
                        monospace = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("300", "800", "1500", "3000").forEach { preset ->
                            val active = waitMs == preset
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { waitMs = preset },
                                shape = RoundedCornerShape(6.dp),
                                color = if (active) StepWaitSoft else SurfaceSubtle,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) StepWait.copy(alpha = 0.45f) else BorderHairline,
                                ),
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${preset}ms",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) StepWait else TextSecondary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                }

                StepType.BACK -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(StepBackSoft, RoundedCornerShape(7.dp))
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = null,
                            tint = StepBack,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.editor_back_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(
    apps: List<InstalledApp>,
    onDismiss: () -> Unit,
    onPick: (InstalledApp) -> Unit,
    onPickActivity: (InstalledApp) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps
        else apps.filter {
            it.label.contains(query, ignoreCase = true) ||
                it.packageName.contains(query, ignoreCase = true)
        }
    }

    StyledModalDialog(
        title = stringResource(R.string.picker_app_title),
        subtitle = stringResource(R.string.picker_app_subtitle, filtered.size),
        icon = Icons.Outlined.Apps,
        iconTint = StepOpen,
        iconBg = StepOpenSoft,
        onDismiss = onDismiss,
        footer = {
            SecondaryActionButton(
                text = stringResource(R.string.action_close),
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                height = 40.dp,
            )
        },
    ) {
        Column {
            StyledTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.picker_app_search),
                leadingIcon = Icons.Outlined.Search,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(7.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderHairline),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.picker_app_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary,
                                )
                            }
                        }
                    }
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(app) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(StepOpenSoft, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = app.label.take(1).uppercase(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StepOpen,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onPickActivity(app) },
                                shape = RoundedCornerShape(6.dp),
                                color = TealSoft,
                                border = BorderStroke(1.dp, TealPrimary.copy(alpha = 0.2f)),
                            ) {
                                Text(
                                    text = stringResource(R.string.picker_app_pick_page),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TealPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                )
                            }
                        }
                        HorizontalDivider(color = BorderHairline)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityPickerDialog(
    packageName: String,
    packageManager: PackageManager,
    onDismiss: () -> Unit,
    onPick: (packageName: String, activityName: String?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var exportedOnly by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var activities by remember { mutableStateOf<List<AppActivityInfo>>(emptyList()) }

    LaunchedEffect(packageName) {
        loading = true
        activities = withContext(Dispatchers.IO) {
            loadPackageActivities(packageManager, packageName)
        }
        loading = false
    }

    val filtered = remember(activities, query, exportedOnly) {
        activities.filter { act ->
            val matchExport = !exportedOnly || act.exported
            val matchQuery = query.isBlank() ||
                act.name.contains(query, ignoreCase = true) ||
                act.label.contains(query, ignoreCase = true)
            matchExport && matchQuery
        }
    }

    StyledModalDialog(
        title = stringResource(R.string.picker_activity_title),
        subtitle = if (loading) packageName else stringResource(R.string.picker_activity_subtitle, packageName, filtered.size),
        icon = Icons.AutoMirrored.Outlined.List,
        iconTint = TealPrimary,
        iconBg = TealSoft,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = stringResource(R.string.picker_activity_only_pkg),
                    onClick = { onPick(packageName, null) },
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                )
                SecondaryActionButton(
                    text = stringResource(R.string.action_close),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    height = 40.dp,
                )
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StyledTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.picker_activity_search),
                leadingIcon = Icons.Outlined.Search,
            )
            StyledToggleRow(
                label = stringResource(R.string.picker_activity_exported_only),
                checked = exportedOnly,
                onCheckedChange = { exportedOnly = it },
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(7.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, BorderHairline),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    if (loading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.picker_activity_loading),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary,
                                )
                            }
                        }
                    } else if (filtered.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.picker_activity_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary,
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.name }) { act ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onPick(packageName, act.name) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = act.shortName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        TagBadge(
                                            text = stringResource(
                                                if (act.exported) R.string.picker_activity_exported
                                                else R.string.picker_activity_internal
                                            ),
                                            textColor = if (act.exported) TealPrimary else AmberAccent,
                                            bgColor = if (act.exported) TealSoft else AmberContainer.copy(alpha = 0.7f),
                                        )
                                    }
                                    Text(
                                        text = act.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = TextTertiary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            HorizontalDivider(color = BorderHairline)
                        }
                    }
                }
            }
        }
    }
}

private fun loadPackageActivities(
    pm: PackageManager,
    packageName: String,
): List<AppActivityInfo> {
    return try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
        }
        info.activities
            .orEmpty()
            .map { act ->
                val label = runCatching { act.loadLabel(pm).toString() }.getOrDefault("")
                AppActivityInfo(
                    name = act.name,
                    label = label,
                    exported = act.exported,
                    permission = act.permission.orEmpty(),
                )
            }
            .distinctBy { it.name }
            .sortedWith(compareByDescending<AppActivityInfo> { it.exported }.thenBy { it.shortName.lowercase() })
    } catch (_: Throwable) {
        emptyList()
    }
}
