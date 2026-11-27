package com.sureapp.android.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sureapp.android.BuildConfig
import com.sureapp.android.data.AppSettings
import com.sureapp.android.data.FrictionConfig
import com.sureapp.android.data.UnlockBehavior
import com.sureapp.android.ui.components.launchActivitySafely
import com.sureapp.android.ui.theme.TabularStyle

@Composable
fun SettingsScreen(
    settings: AppSettings,
    canScheduleExactAlarms: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onResetSettings: () -> Unit,
) {
    val context = LocalContext.current
    var showResetConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Tune unlock strictness, calls, and pause friction",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Re-unlock During Active Session",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                    UnlockBehaviorOption(
                        title = "Resume active session",
                        subtitle = "Keep timer running without prompting until time expires.",
                        selected = settings.unlockBehavior == UnlockBehavior.RESUME_ACTIVE,
                        onClick = {
                            onUpdateSettings { it.copy(unlockBehavior = UnlockBehavior.RESUME_ACTIVE) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    UnlockBehaviorOption(
                        title = "Always ask",
                        subtitle = "Prompt again every single time you unlock.",
                        selected = settings.unlockBehavior == UnlockBehavior.ALWAYS_ASK,
                        onClick = {
                            onUpdateSettings { it.copy(unlockBehavior = UnlockBehavior.ALWAYS_ASK) }
                        },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    UnlockBehaviorOption(
                        title = "15s grace period",
                        subtitle = "Skip prompt if screen was off for 15 seconds or less.",
                        selected = settings.unlockBehavior == UnlockBehavior.GRACE_PERIOD_15S,
                        onClick = {
                            onUpdateSettings { it.copy(unlockBehavior = UnlockBehavior.GRACE_PERIOD_15S) }
                        },
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SettingSwitchRow(
                        title = "Live countdown notification",
                        subtitle = if (settings.showCountdownNotification && !hasNotificationPermission) {
                            "Notification permission not granted; tap to allow."
                        } else {
                            "Show remaining session time and End & Lock action."
                        },
                        checked = settings.showCountdownNotification,
                        onCheckedChange = { checked ->
                            if (checked && !hasNotificationPermission) {
                                onRequestNotificationPermission()
                            }
                            onUpdateSettings { it.copy(showCountdownNotification = checked) }
                        },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    SettingSwitchRow(
                        title = "Ignore during phone & VoIP calls",
                        subtitle = "Never interrupt incoming or active calls.",
                        checked = settings.ignoreDuringCalls,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(ignoreDuringCalls = checked) }
                        },
                    )
                }
            }
        }

        item {
            PauseFrictionEditorCard(
                pauseFriction = settings.pauseFriction,
                onUpdate = { updated ->
                    onUpdateSettings { it.copy(pauseFriction = updated) }
                },
            )
        }

        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) ||
            !isIgnoringBatteryOptimizations
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Device Permissions",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms) {
                            Text(
                                text = "Allow Alarms & Reminders so session timers fire precisely even in Doze.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = { openExactAlarmSettings(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text("Grant Exact Alarms")
                            }
                        }
                        if (!isIgnoringBatteryOptimizations) {
                            Text(
                                text = "Allow unrestricted battery so the system never stops HoldOn in the background.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(
                                onClick = { openBatteryOptimizationSettings(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text("Allow Unrestricted Battery")
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "HoldOn v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { showResetConfirm = true }) {
                    Text("Reset settings")
                }
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset settings?") },
            text = { Text("Restore default unlock behavior, call safety, and pause friction.") },
            confirmButton = {
                Button(onClick = {
                    showResetConfirm = false
                    onResetSettings()
                }) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun UnlockBehaviorOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun PauseFrictionEditorCard(
    pauseFriction: FrictionConfig,
    onUpdate: (FrictionConfig) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Pause HoldOn Friction",
                style = MaterialTheme.typography.titleMedium,
            )
            StepperRow(
                label = "Wait countdown",
                valueText = "${pauseFriction.waitSeconds}s",
                canDecrement = pauseFriction.waitSeconds > 0,
                canIncrement = pauseFriction.waitSeconds < 120,
                onDecrement = {
                    onUpdate(pauseFriction.copy(waitSeconds = (pauseFriction.waitSeconds - 5).coerceAtLeast(0)))
                },
                onIncrement = {
                    onUpdate(pauseFriction.copy(waitSeconds = (pauseFriction.waitSeconds + 5).coerceAtMost(120)))
                },
            )
            StepperRow(
                label = "Verification code length",
                valueText = if (pauseFriction.gibberishLength == 0) "Off" else "${pauseFriction.gibberishLength}",
                canDecrement = pauseFriction.gibberishLength > 0,
                canIncrement = pauseFriction.gibberishLength < 16,
                onDecrement = {
                    onUpdate(pauseFriction.copy(gibberishLength = (pauseFriction.gibberishLength - 2).coerceAtLeast(0)))
                },
                onIncrement = {
                    onUpdate(pauseFriction.copy(gibberishLength = (pauseFriction.gibberishLength + 2).coerceAtMost(16)))
                },
            )
            StepperRow(
                label = "Minimum reason chars",
                valueText = if (pauseFriction.minReasonChars == 0) "Off" else "${pauseFriction.minReasonChars}",
                canDecrement = pauseFriction.minReasonChars > 0,
                canIncrement = pauseFriction.minReasonChars < 60,
                onDecrement = {
                    onUpdate(pauseFriction.copy(minReasonChars = (pauseFriction.minReasonChars - 5).coerceAtLeast(0)))
                },
                onIncrement = {
                    onUpdate(pauseFriction.copy(minReasonChars = (pauseFriction.minReasonChars + 5).coerceAtMost(60)))
                },
            )
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            FilledTonalIconButton(
                onClick = onDecrement,
                enabled = canDecrement,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease $label",
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = valueText,
                style = MaterialTheme.typography.titleMedium.merge(TabularStyle),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 48.dp),
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                enabled = canIncrement,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase $label",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchActivitySafely(context, intent)
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (!launchActivitySafely(context, intent)) {
        val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        launchActivitySafely(context, fallback)
    }
}
