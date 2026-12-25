package me.yoganata.halo.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import me.yoganata.halo.R
import me.yoganata.halo.domain.bloom.BloomActionId
import me.yoganata.halo.domain.bloom.BloomActionPolicy
import me.yoganata.halo.domain.bloom.BloomDefaults
import me.yoganata.halo.domain.model.BubbleDefaults as BubbleFadeDefaults
import me.yoganata.halo.domain.model.LaunchableApp
import me.yoganata.halo.ui.bloom.bloomActionIcon
import me.yoganata.halo.ui.bloom.bloomActionLabelRes

/**
 * Compact Stage 4 customization: idle fade opacity and the ordered 1–5 bubble action slots.
 * Every change is persisted and observed by the live bubble service, so an active bubble
 * updates without being restarted.
 */
@Composable
fun CustomizeSection(
    idleOpacity: Float,
    actions: List<BloomActionId>,
    openAppPackage: String?,
    launchableApps: List<LaunchableApp>,
    onIdleOpacityChanged: (Float) -> Unit,
    onActionsChanged: (List<BloomActionId>) -> Unit,
    onOpenAppPackageChanged: (String?) -> Unit,
    onRefreshLaunchableApps: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.customize_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 4.dp)
                .semantics { heading() },
        )
        IdleOpacityCard(
            idleOpacity = idleOpacity,
            onIdleOpacityChanged = onIdleOpacityChanged,
        )
        BloomActionsCard(
            actions = actions,
            openAppPackage = openAppPackage,
            launchableApps = launchableApps,
            onActionsChanged = onActionsChanged,
            onOpenAppPackageChanged = onOpenAppPackageChanged,
            onRefreshLaunchableApps = onRefreshLaunchableApps,
        )
    }
}

@Composable
private fun IdleOpacityCard(
    idleOpacity: Float,
    onIdleOpacityChanged: (Float) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp)) {
            IdleOpacityControl(
                idleOpacity = idleOpacity,
                onIdleOpacityChanged = onIdleOpacityChanged,
            )
        }
    }
}

@Composable
private fun IdleOpacityControl(
    idleOpacity: Float,
    onIdleOpacityChanged: (Float) -> Unit,
) {
    val sliderState = rememberSliderState(
        value = BubbleFadeDefaults.clampIdleOpacity(idleOpacity),
        trackRange = BubbleFadeDefaults.MIN_IDLE_OPACITY..BubbleFadeDefaults.MAX_IDLE_OPACITY,
    )
    LaunchedEffect(idleOpacity) {
        val clamped = BubbleFadeDefaults.clampIdleOpacity(idleOpacity)
        if (sliderState.value != clamped) {
            sliderState.value = clamped
        }
    }
    val percent = (sliderState.value * 100f).roundToInt()
    val sliderLabel = stringResource(R.string.customize_opacity_a11y, percent)

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.customize_opacity_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.customize_opacity_value, percent),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Slider(
            state = sliderState,
            onValueChange = { value -> sliderState.value = value },
            onValueChangeFinished = { onIdleOpacityChanged(sliderState.value) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics { contentDescription = sliderLabel },
        )
    }
}

@Composable
private fun BloomActionsCard(
    actions: List<BloomActionId>,
    openAppPackage: String?,
    launchableApps: List<LaunchableApp>,
    onActionsChanged: (List<BloomActionId>) -> Unit,
    onOpenAppPackageChanged: (String?) -> Unit,
    onRefreshLaunchableApps: () -> Unit,
) {
    val selected = BloomActionPolicy.normalize(actions)
    val available = BloomActionId.entries.filterNot { it in selected }
    val canAdd = BloomActionPolicy.canAdd(selected)
    val canRemove = BloomActionPolicy.canRemove(selected)
    val usesDefaults = selected == BloomDefaults.DEFAULT_ACTIONS
    var showAvailable by rememberSaveable { mutableStateOf(false) }
    var showAppPicker by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showAppPicker) {
        if (showAppPicker) onRefreshLaunchableApps()
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.customize_actions_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            R.string.customize_actions_count,
                            selected.size,
                            BloomActionPolicy.MAX_ACTIONS,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(
                        if (canAdd) {
                            R.string.customize_actions_body
                        } else {
                            R.string.customize_actions_full_hint
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            selected.forEachIndexed { index, actionId ->
                val isOpenApp = actionId == BloomActionId.OPEN_APP
                SelectedActionRow(
                    actionId = actionId,
                    index = index,
                    lastIndex = selected.lastIndex,
                    canRemove = canRemove,
                    openAppPackage = openAppPackage,
                    onOpenAppClick = if (isOpenApp) {
                        { showAppPicker = true }
                    } else {
                        null
                    },
                    onMoveUp = {
                        onActionsChanged(BloomActionPolicy.move(selected, actionId, -1))
                    },
                    onMoveDown = {
                        onActionsChanged(BloomActionPolicy.move(selected, actionId, 1))
                    },
                    onRemove = {
                        onActionsChanged(BloomActionPolicy.toggle(selected, actionId))
                    },
                )
            }
            if (canAdd && available.isNotEmpty()) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(
                            role = Role.Button,
                            onClick = { showAvailable = !showAvailable },
                        )
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.customize_actions_add_more),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showAvailable) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (showAvailable) {
                    available.forEach { actionId ->
                        AvailableActionRow(
                            actionId = actionId,
                            onAdd = {
                                onActionsChanged(BloomActionPolicy.toggle(selected, actionId))
                                if (actionId == BloomActionId.OPEN_APP) {
                                    showAppPicker = true
                                }
                            },
                        )
                    }
                }
            }
            if (!usesDefaults) {
                TextButton(
                    onClick = { onActionsChanged(BloomDefaults.DEFAULT_ACTIONS) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.customize_actions_reset),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
    if (showAppPicker) {
        AppPickerDialog(
            currentPackage = openAppPackage,
            apps = launchableApps,
            onSelect = { packageName ->
                onOpenAppPackageChanged(packageName)
                showAppPicker = false
            },
            onDismiss = { showAppPicker = false },
        )
    }
}

@Composable
private fun SelectedActionRow(
    actionId: BloomActionId,
    index: Int,
    lastIndex: Int,
    canRemove: Boolean,
    openAppPackage: String?,
    onOpenAppClick: (() -> Unit)?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val shortcut = if (actionId == BloomActionId.OPEN_APP) {
        rememberAppShortcut(openAppPackage)
    } else {
        null
    }
    val label = if (shortcut != null) {
        appShortcutActionLabel(shortcut)
    } else {
        stringResource(bloomActionLabelRes(actionId))
    }
    val changeLabel = stringResource(R.string.open_app_change)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionBadge(actionId = actionId, emphasized = true, icon = shortcut?.icon)
        Spacer(Modifier.width(8.dp))
        val titleModifier = if (onOpenAppClick != null) {
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = changeLabel,
                    onClick = onOpenAppClick,
                )
                .padding(vertical = 4.dp)
        } else {
            Modifier
                .weight(1f)
                .padding(vertical = 2.dp)
        }
        Column(
            modifier = titleModifier,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (onOpenAppClick != null) {
                    stringResource(R.string.customize_actions_slot_change, index + 1)
                } else {
                    stringResource(R.string.customize_actions_slot, index + 1)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMoveUp, enabled = index > 0) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.customize_actions_move_up, label),
            )
        }
        IconButton(onClick = onMoveDown, enabled = index < lastIndex) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.customize_actions_move_down, label),
            )
        }
        IconButton(onClick = onRemove, enabled = canRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.customize_actions_remove, label),
            )
        }
    }
}

@Composable
private fun AvailableActionRow(
    actionId: BloomActionId,
    onAdd: () -> Unit,
) {
    val label = stringResource(bloomActionLabelRes(actionId))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(start = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionBadge(actionId = actionId, emphasized = false)
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 2.dp),
        )
        IconButton(onClick = onAdd) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.customize_actions_add, label),
            )
        }
    }
}

@Composable
private fun ActionBadge(actionId: BloomActionId, emphasized: Boolean, icon: ImageBitmap? = null) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .background(
                color = if (emphasized) {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp)),
            )
        } else {
            Icon(
                imageVector = bloomActionIcon(actionId),
                contentDescription = null,
                tint = if (emphasized) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun AppPickerDialog(
    currentPackage: String?,
    apps: List<LaunchableApp>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val selectedPackage = currentPackage ?: context.packageName
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            apps
        } else {
            apps.filter { app ->
                app.label.contains(trimmed, ignoreCase = true) ||
                    app.packageName.contains(trimmed, ignoreCase = true)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.open_app_pick_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.open_app_close),
                        )
                    }
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.open_app_search_hint),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.open_app_search_clear),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = CircleShape,
                )
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (apps.isEmpty()) R.string.open_app_loading else R.string.open_app_empty,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            AppPickerRow(
                                app = app,
                                selected = app.packageName == selectedPackage,
                                onClick = { onSelect(app.packageName) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppPickerRow(
    app: LaunchableApp,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
