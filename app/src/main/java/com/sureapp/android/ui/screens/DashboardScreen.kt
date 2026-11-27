package com.sureapp.android.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sureapp.android.data.ActiveSession
import com.sureapp.android.data.AppSettings
import com.sureapp.android.data.FrictionConfig
import com.sureapp.android.data.SessionOutcome
import com.sureapp.android.data.SessionRecord
import com.sureapp.android.domain.FrictionValidator
import com.sureapp.android.ui.components.BreathingCountdownRing
import com.sureapp.android.ui.components.CategoryIconBadge
import com.sureapp.android.ui.components.SessionRecordRow
import com.sureapp.android.ui.components.launchActivitySafely
import com.sureapp.android.ui.components.rememberReduceMotion
import com.sureapp.android.ui.overlay.NoPasteTextToolbar
import com.sureapp.android.ui.theme.TabularStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun DashboardScreen(
    isAccessibilityEnabled: Boolean,
    isServiceConnected: Boolean,
    hasNotificationPermission: Boolean,
    canScheduleExactAlarms: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    activeSession: ActiveSession?,
    remainingSeconds: Int,
    settings: AppSettings,
    history: List<SessionRecord>,
    onRequestNotificationPermission: () -> Unit,
    onTestGate: () -> Unit,
    onEndAndLockNow: () -> Unit,
    onPauseConfirmed: (Int) -> Unit,
    onResumeProtection: () -> Unit,
    onViewAllHistory: () -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var showRestrictedGuide by remember { mutableStateOf(false) }
    var showPauseSheet by remember { mutableStateOf(false) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowEpochMs = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(settings.pausedUntilEpochMs) {
        while (true) {
            val current = System.currentTimeMillis()
            nowEpochMs = current
            val remainingMs = settings.pausedUntilEpochMs - current
            if (remainingMs <= 0L) break
            delay(minOf(15_000L, remainingMs))
        }
        nowEpochMs = System.currentTimeMillis()
    }

    val isPaused = settings.pausedUntilEpochMs > nowEpochMs
    val todayStats = remember(history, nowEpochMs) { computeTodayStats(history, nowEpochMs) }
    val recentUnlocks = remember(history) { history.take(3) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val needsExactAlarm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !canScheduleExactAlarms
    val needsBatteryExemption = !isIgnoringBatteryOptimizations

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "HoldOn",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Intentional unlock gate",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusHeaderPill(
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    isServiceConnected = isServiceConnected,
                    isPaused = isPaused,
                )
            }
        }

        if (!isServiceConnected) {
            item {
                ServiceStatusCard(
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    showRestrictedGuide = showRestrictedGuide,
                    onToggleRestrictedGuide = { showRestrictedGuide = !showRestrictedGuide },
                    onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
                    onOpenAppInfo = { openAppInfo(context) },
                    onOpenBatterySettings = { openBatterySettings(context) },
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            item {
                NotificationPermissionCard(onRequestPermission = onRequestNotificationPermission)
            }
        }

        if (isAccessibilityEnabled && (needsExactAlarm || needsBatteryExemption)) {
            item {
                OemReliabilityCard(
                    needsExactAlarm = needsExactAlarm,
                    needsBatteryExemption = needsBatteryExemption,
                    onOpenExactAlarms = { openExactAlarmSettings(context) },
                    onOpenBatterySettings = { openBatterySettings(context) },
                )
            }
        }

        if (isPaused) {
            item {
                val minsLeft = (((settings.pausedUntilEpochMs - nowEpochMs) + 59_999L) / 60_000L)
                    .coerceAtLeast(1L)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protection Paused",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "Resumes automatically in ${minsLeft}m",
                                style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                        TextButton(
                            onClick = onResumeProtection,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            ),
                        ) {
                            Text("Resume Now", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (activeSession != null) {
            item {
                ActiveSessionCard(
                    session = activeSession,
                    remainingSeconds = remainingSeconds,
                    onEndAndLockNow = onEndAndLockNow,
                )
            }
        }

        item {
            TodaySummaryCard(stats = todayStats)
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onTestGate,
                        enabled = isServiceConnected,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Test Gate",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FilledTonalButton(
                        onClick = { showPauseSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PauseCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Pause HoldOn",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!isServiceConnected) {
                    Text(
                        text = if (isAccessibilityEnabled) {
                            "Accessibility is enabled, but the service is currently stopped. Re-toggle it in Accessibility Settings."
                        } else {
                            "Enable HoldOn in Accessibility Settings above to activate Test Gate and unlock gating."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            RecentUnlocksSection(
                recentUnlocks = recentUnlocks,
                timeFormat = timeFormat,
                onViewAllHistory = onViewAllHistory,
            )
        }
    }

    if (showPauseSheet) {
        PauseFrictionBottomSheet(
            friction = settings.pauseFriction,
            onDismiss = { showPauseSheet = false },
            onConfirmPause = { minutes ->
                showPauseSheet = false
                onPauseConfirmed(minutes)
            },
        )
    }
}

@Composable
private fun StatusHeaderPill(
    isAccessibilityEnabled: Boolean,
    isServiceConnected: Boolean,
    isPaused: Boolean,
) {
    val (label, containerColor, contentColor, dotColor) = when {
        isPaused -> listOf(
            "Paused",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
        )
        isServiceConnected -> listOf(
            "Protected",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.primary,
        )
        isAccessibilityEnabled -> listOf(
            "Stopped",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
        )
        else -> listOf(
            "Setup needed",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
            MaterialTheme.colorScheme.tertiary,
        )
    }

    Surface(
        shape = CircleShape,
        color = containerColor as androidx.compose.ui.graphics.Color,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor as androidx.compose.ui.graphics.Color),
            )
            Text(
                text = label as String,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor as androidx.compose.ui.graphics.Color,
            )
        }
    }
}

@Composable
private fun ServiceStatusCard(
    isAccessibilityEnabled: Boolean,
    showRestrictedGuide: Boolean,
    onToggleRestrictedGuide: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    if (isAccessibilityEnabled) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Column {
                        Text(
                            text = "Service Stopped by System",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = "Accessibility is enabled, but your phone stopped the background service. Re-toggle HoldOn and allow unrestricted battery.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.9f),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text("Accessibility", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Text("Battery", maxLines = 1)
                    }
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Setup Required",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Enable HoldOn Accessibility Service to gate unlocks.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                    shape = CircleShape,
                ) {
                    Text("Enable Accessibility")
                }

                FilledTonalButton(
                    onClick = onToggleRestrictedGuide,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text(
                        text = "Can't turn it on? Restricted settings guide",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = if (showRestrictedGuide) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = null,
                    )
                }

                AnimatedVisibility(visible = showRestrictedGuide) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Android 13-15 Restricted Settings:",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "1. Tap the greyed-out \"HoldOn\" entry in Accessibility Settings first (under Installed apps or Downloaded apps).\n" +
                                    "2. Tap \"Open App Info\" below -> 3-dot menu (top-right) -> \"Allow restricted settings\".\n" +
                                    "3. Return to Accessibility Settings -> HoldOn -> turn ON.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onOpenAppInfo,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                shape = CircleShape,
                            ) {
                                Text("Open App Info")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationPermissionCard(onRequestPermission: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Allow Notifications",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Shows live timer and quick End & Lock control.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(
                onClick = onRequestPermission,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = CircleShape,
            ) {
                Text("Allow")
            }
        }
    }
}

@Composable
private fun OemReliabilityCard(
    needsExactAlarm: Boolean,
    needsBatteryExemption: Boolean,
    onOpenExactAlarms: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Keep Timers Reliable",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Allow exact alarms and unrestricted battery so Android never delays or stops active session timers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (needsExactAlarm) {
                    FilledTonalButton(
                        onClick = onOpenExactAlarms,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Exact Alarms", maxLines = 1)
                    }
                }
                if (needsBatteryExemption) {
                    FilledTonalButton(
                        onClick = onOpenBatterySettings,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryChargingFull,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Battery", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveSessionCard(
    session: ActiveSession,
    remainingSeconds: Int,
    onEndAndLockNow: () -> Unit,
) {
    val clamped = remainingSeconds.coerceAtLeast(0)
    val total = session.totalUsedSeconds.coerceAtLeast(1)
    val progress = ((total - clamped).toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val timeFormatted = String.format(Locale.US, "%02d:%02d", clamped / 60, clamped % 60)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CategoryIconBadge(
                        categoryId = session.categoryId,
                        emoji = session.emoji,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        size = 40.dp,
                        cornerRadius = 12.dp,
                    )
                    Column {
                        Text(
                            text = "ACTIVE SESSION",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = session.categoryName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!session.customReason.isNullOrBlank()) {
                            Text(
                                text = session.customReason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Text(
                    text = timeFormatted,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )

            FilledTonalButton(
                onClick = onEndAndLockNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("End & Lock Now", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TodaySummaryCard(stats: TodayStats) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Today's Summary",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SummaryStatColumn(
                    label = "Gated",
                    value = stats.unlocksGated.toString(),
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.height(34.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                )
                SummaryStatColumn(
                    label = "Resisted",
                    value = stats.distractionsResisted.toString(),
                    highlight = true,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.height(34.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                )
                SummaryStatColumn(
                    label = "Intentional",
                    value = stats.intentionalLabel,
                    highlight = false,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.merge(TabularStyle),
            color = if (highlight) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecentUnlocksSection(
    recentUnlocks: List<SessionRecord>,
    timeFormat: SimpleDateFormat,
    onViewAllHistory: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent Unlocks",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (recentUnlocks.isNotEmpty()) {
                TextButton(
                    onClick = onViewAllHistory,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("See all")
                }
            }
        }

        if (recentUnlocks.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Text(
                    text = "Your recent unlock decisions will appear here once you lock or complete a session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    recentUnlocks.forEachIndexed { index, record ->
                        SessionRecordRow(
                            record = record,
                            timeFormat = timeFormat,
                        )
                        if (index < recentUnlocks.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PauseFrictionBottomSheet(
    friction: FrictionConfig,
    onDismiss: () -> Unit,
    onConfirmPause: (Int) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val reduceMotion = rememberReduceMotion()
    var selectedMinutes by remember { mutableIntStateOf(15) }
    var waitRemaining by remember(friction.waitSeconds) {
        mutableIntStateOf(friction.waitSeconds.coerceAtLeast(0))
    }
    val gibberishTarget = remember(friction.gibberishLength) {
        if (friction.gibberishLength > 0) {
            FrictionValidator.generateGibberish(friction.gibberishLength)
        } else {
            ""
        }
    }
    var gibberishInput by remember { mutableStateOf("") }
    var reasonInput by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    if (friction.waitSeconds > 0) {
        LaunchedEffect(friction.waitSeconds) {
            val endElapsed = SystemClock.elapsedRealtime() + friction.waitSeconds * 1000L
            while (true) {
                val remMs = endElapsed - SystemClock.elapsedRealtime()
                if (remMs <= 0L) {
                    waitRemaining = 0
                    break
                }
                waitRemaining = ((remMs + 999L) / 1000L).toInt()
                delay(minOf(250L, remMs))
            }
        }
    }

    val waitOk = waitRemaining <= 0
    val gibberishOk = gibberishTarget.isEmpty() ||
        FrictionValidator.isGibberishMatch(gibberishTarget, gibberishInput)
    val reasonValidation = if (friction.minReasonChars > 0) {
        FrictionValidator.validateReason(reasonInput, friction.minReasonChars)
    } else {
        null
    }
    val reasonOk = reasonValidation?.isValid ?: true
    val canPause = waitOk && gibberishOk && reasonOk

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pause HoldOn",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Temporarily pause unlock gating. Any active session will end.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 30, 60).forEach { mins ->
                    FilterChip(
                        selected = selectedMinutes == mins,
                        onClick = { selectedMinutes = mins },
                        label = {
                            Text(
                                text = if (mins == 60) "1h" else "${mins}m",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                                style = TabularStyle,
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    )
                }
            }

            if (friction.waitSeconds > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BreathingCountdownRing(
                            totalSeconds = friction.waitSeconds,
                            remainingSeconds = waitRemaining,
                            reduceMotion = reduceMotion,
                            size = 50.dp,
                        )
                        val unit = if (waitRemaining == 1) "second" else "seconds"
                        Text(
                            text = if (waitOk) {
                                "Wait check complete"
                            } else {
                                "Please wait $waitRemaining $unit before pausing."
                            },
                            style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                            color = if (waitOk) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }

            if (gibberishTarget.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    Text(
                        text = gibberishTarget,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        textAlign = TextAlign.Center,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        letterSpacing = 2.5.sp,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                CompositionLocalProvider(LocalTextToolbar provides NoPasteTextToolbar) {
                    OutlinedTextField(
                        value = gibberishInput,
                        onValueChange = { next ->
                            if (next.length - gibberishInput.length <= 1) {
                                gibberishInput = next.uppercase().take(gibberishTarget.length + 4)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Type verification code") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        trailingIcon = if (gibberishOk) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Code matches",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done,
                        ),
                        supportingText = {
                            Text(
                                text = if (gibberishOk) "Code matches" else "Dashes optional; type manually",
                                color = if (gibberishOk) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        },
                    )
                }
            }

            if (friction.minReasonChars > 0) {
                CompositionLocalProvider(LocalTextToolbar provides NoPasteTextToolbar) {
                    OutlinedTextField(
                        value = reasonInput,
                        onValueChange = { next ->
                            reasonInput = next.take(160)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Why pause? (min ${friction.minReasonChars} chars)") },
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done,
                        ),
                        isError = reasonInput.isNotEmpty() && !reasonOk,
                        supportingText = {
                            val msg = if (reasonOk) {
                                "Reason accepted"
                            } else {
                                reasonValidation?.errorMessage ?: ""
                            }
                            Text(
                                text = msg,
                                color = if (reasonOk) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp),
                    shape = CircleShape,
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (submitted) return@Button
                        submitted = true
                        onConfirmPause(selectedMinutes)
                    },
                    enabled = canPause,
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 50.dp),
                    shape = CircleShape,
                ) {
                    Text("Pause (${if (selectedMinutes == 60) "1h" else "${selectedMinutes}m"})")
                }
            }
        }
    }
}

private data class TodayStats(
    val unlocksGated: Int,
    val distractionsResisted: Int,
    val intentionalLabel: String,
)

private fun computeTodayStats(history: List<SessionRecord>, nowEpochMs: Long): TodayStats {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowEpochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val dayStartMs = cal.timeInMillis
    val today = history.filter { it.endedAtEpochMs >= dayStartMs }
    val resisted = today.count { it.outcome == SessionOutcome.LOCKED_IMMEDIATELY }
    val totalSec = today.sumOf { it.effectiveUsedSeconds }
    val label = when {
        totalSec == 0 -> "0m"
        totalSec < 60 -> "<1m"
        else -> "${totalSec / 60}m"
    }
    return TodayStats(
        unlocksGated = today.size,
        distractionsResisted = resisted,
        intentionalLabel = label,
    )
}

private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    launchActivitySafely(context, intent)
}

private fun openAppInfo(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    launchActivitySafely(context, intent)
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!launchActivitySafely(context, intent)) {
            openAppInfo(context)
        }
    }
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (!launchActivitySafely(context, intent)) {
        openAppInfo(context)
    }
}
