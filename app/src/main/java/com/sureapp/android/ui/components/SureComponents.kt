package com.sureapp.android.ui.components

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sureapp.android.data.SessionOutcome
import com.sureapp.android.data.SessionRecord
import com.sureapp.android.ui.theme.TabularStyle
import kotlinx.coroutines.delay
import java.text.BreakIterator
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

fun Modifier.pressScale(
    interactionSource: InteractionSource,
    reduceMotion: Boolean = false,
): Modifier = composed {
    if (reduceMotion) return@composed this
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "pressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun CategoryIconBadge(
    categoryId: String?,
    emoji: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentTint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 32.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier,
) {
    val vector = resolveBuiltInIcon(categoryId = categoryId, emoji = emoji)
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (vector != null) {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = contentTint,
                    modifier = Modifier.size(size * 0.56f),
                )
            } else {
                Text(
                    text = emoji.ifBlank { "🎯" },
                    fontSize = (size.value * 0.50f).sp,
                )
            }
        }
    }
}

private fun resolveBuiltInIcon(categoryId: String?, emoji: String): ImageVector? {
    if (emoji == "🛡️") return Icons.Rounded.Shield
    return when (categoryId) {
        "quick_look", "quick_check", "debug_short" -> if (emoji == "⚡") Icons.Rounded.Bolt else null
        "reply", "messaging" -> if (emoji == "💬") Icons.Rounded.ChatBubbleOutline else null
        "study", "focus", "study_work" -> if (emoji == "📚") Icons.AutoMirrored.Rounded.MenuBook else null
        "youtube", "watch" -> if (emoji == "▶️") Icons.Rounded.PlayCircleOutline else null
        "just_bored" -> when (emoji) {
            "⏳" -> Icons.Rounded.HourglassBottom
            "📱" -> Icons.Rounded.Smartphone
            else -> null
        }
        "scrolling" -> if (emoji == "📱") Icons.Rounded.Smartphone else null
        "time_pass" -> if (emoji == "⏳") Icons.Rounded.HourglassBottom else null
        "something_else", "custom" -> if (emoji == "✍️") Icons.Rounded.EditNote else null
        else -> when (emoji) {
            "⚡" -> Icons.Rounded.Bolt
            "💬" -> Icons.Rounded.ChatBubbleOutline
            "📚" -> Icons.AutoMirrored.Rounded.MenuBook
            "▶️" -> Icons.Rounded.PlayCircleOutline
            "📱" -> Icons.Rounded.Smartphone
            "⏳" -> Icons.Rounded.HourglassBottom
            "✍️" -> Icons.Rounded.EditNote
            else -> null
        }
    }
}

@Composable
fun BreathingCountdownRing(
    totalSeconds: Int,
    remainingSeconds: Int,
    reduceMotion: Boolean,
    size: Dp = 56.dp,
    progressOverride: Float? = null,
    modifier: Modifier = Modifier,
) {
    val safeTotal = totalSeconds.coerceAtLeast(1)
    val done = remainingSeconds <= 0
    val targetProgress = (1f - (remainingSeconds.toFloat() / safeTotal)).coerceIn(0f, 1f)
    // Run 32ms arc interpolation strictly inside the ring so parent forms only recompose at 1Hz.
    var smoothProgress by remember(totalSeconds) {
        mutableFloatStateOf(if (totalSeconds > 0) 0f else 1f)
    }
    if (!reduceMotion && progressOverride == null && totalSeconds > 0) {
        LaunchedEffect(totalSeconds) {
            val totalMs = totalSeconds * 1000L
            val startElapsed = SystemClock.elapsedRealtime()
            val endElapsed = startElapsed + totalMs
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val remMs = endElapsed - now
                if (remMs <= 0L) {
                    smoothProgress = 1f
                    break
                }
                smoothProgress = ((now - startElapsed).toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                delay(minOf(32L, remMs))
            }
        }
    }

    val pulseScale = if (!done && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "haloPulse")
        val p by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "haloScale",
        )
        p
    } else {
        1f
    }

    val ringColor = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val haloColor = MaterialTheme.colorScheme.tertiary.copy(alpha = if (done) 0f else 0.14f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sweepProgress = when {
                done -> 1f
                progressOverride != null -> progressOverride.coerceIn(0f, 1f)
                reduceMotion -> targetProgress
                else -> smoothProgress
            }
            val strokePx = 4.dp.toPx()
            val radius = (this.size.minDimension - strokePx) / 2f
            if (!done) {
                drawCircle(
                    color = haloColor,
                    radius = radius * pulseScale,
                )
            }
            drawCircle(
                color = trackColor,
                radius = radius,
                style = Stroke(width = strokePx),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * sweepProgress,
                useCenter = false,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        AnimatedContent(
            targetState = done,
            transitionSpec = {
                fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            },
            label = "waitRingCenter",
        ) { isComplete ->
            if (isComplete) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Wait complete",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Text(
                    text = "${remainingSeconds}s",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TabularStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

fun firstGraphemeCluster(input: String): String {
    if (input.isEmpty()) return ""
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(input)
    val start = iterator.first()
    val end = iterator.next()
    return if (end != BreakIterator.DONE && end > start) {
        input.substring(start, end)
    } else {
        input.take(1)
    }
}

fun launchActivitySafely(context: Context, intent: Intent): Boolean {
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
fun SessionRecordRow(
    record: SessionRecord,
    timeFormat: SimpleDateFormat,
    modifier: Modifier = Modifier,
) {
    val (badgeLabel, badgeContainer, badgeText) = when (record.outcome) {
        SessionOutcome.LOCKED_IMMEDIATELY -> Triple(
            "Resisted",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        SessionOutcome.COMPLETED -> Triple(
            "Completed",
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        SessionOutcome.EXTENDED_THEN_LOCKED -> Triple(
            "Extended",
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        SessionOutcome.ENDED_EARLY -> Triple(
            "Ended Early",
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val totalSeconds = record.effectiveUsedSeconds
    val durationLabel = when {
        totalSeconds == 0 -> "0m"
        totalSeconds < 60 -> "${totalSeconds}s"
        totalSeconds % 60 == 0 -> "${totalSeconds / 60}m"
        else -> "${totalSeconds / 60}m ${totalSeconds % 60}s"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CategoryIconBadge(
            categoryId = null,
            emoji = record.emoji,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentTint = MaterialTheme.colorScheme.onSurface,
            size = 36.dp,
            cornerRadius = 10.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = record.categoryName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!record.customReason.isNullOrBlank()) {
                Text(
                    text = record.customReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${timeFormat.format(Date(record.endedAtEpochMs))} · $durationLabel" +
                    if (record.extensionsCount > 0) " (${record.extensionsCount} ext)" else "",
                style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Surface(
            color = badgeContainer,
            shape = RoundedCornerShape(999.dp),
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeText,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
