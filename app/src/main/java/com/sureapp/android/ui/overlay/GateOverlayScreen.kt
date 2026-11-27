package com.sureapp.android.ui.overlay

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sureapp.android.data.PurposeCategory
import com.sureapp.android.domain.FrictionMode
import com.sureapp.android.domain.FrictionValidator
import com.sureapp.android.domain.GateUiState
import com.sureapp.android.ui.components.BreathingCountdownRing
import com.sureapp.android.ui.components.CategoryIconBadge
import com.sureapp.android.ui.components.pressScale
import com.sureapp.android.ui.components.rememberReduceMotion
import com.sureapp.android.ui.theme.CompleteContainerDark
import com.sureapp.android.ui.theme.OnCompleteContainerDark
import com.sureapp.android.ui.theme.TabularStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PopupScrimColor = Color(0xFF070908).copy(alpha = 0.22f)

/**
 * Disables selection/paste floating toolbar inside anti-bypass friction text fields.
 */
object NoPasteTextToolbar : TextToolbar {
    override val status: TextToolbarStatus = TextToolbarStatus.Hidden

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?,
    ) {
        // Intentionally suppressed to block copy/paste shortcuts.
    }

    override fun hide() {
        // No-op.
    }
}

data class GateOverlayCallbacks(
    val onCategoryAndDurationSelected: (PurposeCategory, Int, String?) -> Unit,
    val onFrictionCompleted: (String?) -> Unit,
    val onBackFromFriction: () -> Unit,
    val onExtendSelected: (Int) -> Unit,
    val onLockRequested: () -> Unit,
)

@Composable
fun GateOverlayScreen(
    gateState: GateUiState,
    callbacks: GateOverlayCallbacks,
) {
    if (gateState is GateUiState.Hidden) return
    val reduceMotion = rememberReduceMotion()
    val scrimInteraction = remember { MutableInteractionSource() }
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 500

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PopupScrimColor)
            .clickable(interactionSource = scrimInteraction, indication = null) {}
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding()
            .padding(
                start = 12.dp,
                end = 12.dp,
                top = 16.dp,
                bottom = if (isImeVisible || isCompactHeight) 12.dp else 52.dp,
            ),
        contentAlignment = if (isCompactHeight && !isImeVisible) Alignment.Center else Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 420.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            shadowElevation = 16.dp,
        ) {
            AnimatedContent(
                targetState = gateState,
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (fadeIn(tween(180)) + scaleIn(animationSpec = tween(200), initialScale = 0.97f))
                            .togetherWith(fadeOut(tween(130)))
                    }
                },
                label = "gateStateTransition",
            ) { activeState ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    when (activeState) {
                        is GateUiState.Hidden -> Unit
                        is GateUiState.UnlockPrompt -> UnlockPromptContent(activeState, callbacks, reduceMotion)
                        is GateUiState.FrictionPrompt -> {
                            key(activeState.mode, activeState.category.id, activeState.gibberishTarget) {
                                FrictionPromptContent(activeState, callbacks, reduceMotion)
                            }
                        }
                        is GateUiState.TimeUpPrompt -> TimeUpPromptContent(activeState, callbacks, reduceMotion)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnlockPromptContent(
    state: GateUiState.UnlockPrompt,
    callbacks: GateOverlayCallbacks,
    reduceMotion: Boolean,
) {
    val categories = state.categories
    if (categories.isEmpty()) return

    val view = LocalView.current
    var selectedId by remember(categories) { mutableStateOf<String?>(null) }
    val selectedCategory = categories.firstOrNull { it.id == selectedId }

    var selectedMinutes by remember(selectedCategory?.id) {
        mutableIntStateOf((selectedCategory?.defaultMinutes ?: 5).coerceIn(1, 120))
    }
    var customPurpose by remember(selectedCategory?.id) { mutableStateOf("") }
    var actionSubmitted by remember(state) { mutableStateOf(false) }

    fun submitSelection(category: PurposeCategory) {
        if (actionSubmitted) return
        actionSubmitted = true
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        callbacks.onCategoryAndDurationSelected(
            category,
            selectedMinutes * 60,
            customPurpose.trim().takeIf { it.isNotEmpty() },
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "HoldOn",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "What brings you here?",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.isTestMode) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(
                    text = "Test",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }

    val rows = categories.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { rowItems ->
            if (rowItems.size == 1) {
                val category = rowItems.first()
                FullWidthCategoryTile(
                    category = category,
                    isSelected = category.id == selectedCategory?.id,
                    reduceMotion = reduceMotion,
                    onClick = {
                        if (selectedId == category.id) {
                            submitSelection(category)
                        } else {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            selectedId = category.id
                            selectedMinutes = category.defaultMinutes.coerceIn(1, 120)
                        }
                    },
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { category ->
                        CategoryGridTile(
                            category = category,
                            isSelected = category.id == selectedCategory?.id,
                            reduceMotion = reduceMotion,
                            onClick = {
                                if (selectedId == category.id) {
                                    submitSelection(category)
                                } else {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    selectedId = category.id
                                    selectedMinutes = category.defaultMinutes.coerceIn(1, 120)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    AnimatedVisibility(
        visible = selectedCategory != null,
        enter = if (reduceMotion) {
            fadeIn(tween(0))
        } else {
            expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) + fadeIn(tween(180))
        },
        exit = if (reduceMotion) {
            fadeOut(tween(0))
        } else {
            shrinkVertically(tween(140)) + fadeOut(tween(120))
        },
    ) {
        val activeCategory = selectedCategory ?: return@AnimatedVisibility
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (activeCategory.isCustomPurpose && activeCategory.friction.minReasonChars == 0) {
                OutlinedTextField(
                    value = customPurpose,
                    onValueChange = { customPurpose = it.take(120) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("What specifically are you checking?") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val presets = activeCategory.presetMinutes.take(3)
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        presets.forEach { preset ->
                            DurationChip(
                                label = "${preset}m",
                                selected = selectedMinutes == preset,
                                reduceMotion = reduceMotion,
                                onClick = { selectedMinutes = preset.coerceIn(1, 120) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OverlayStepperButton(
                            icon = Icons.Rounded.Remove,
                            contentDescription = "Decrease minutes",
                            enabled = selectedMinutes > 1,
                            reduceMotion = reduceMotion,
                            onClick = { selectedMinutes = (selectedMinutes - 1).coerceAtLeast(1) },
                        )
                        Text(
                            text = "${selectedMinutes}m",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            style = TabularStyle,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(min = 38.dp),
                        )
                        OverlayStepperButton(
                            icon = Icons.Rounded.Add,
                            contentDescription = "Increase minutes",
                            enabled = selectedMinutes < 120,
                            reduceMotion = reduceMotion,
                            onClick = { selectedMinutes = (selectedMinutes + 1).coerceAtMost(120) },
                        )
                    }
                }
            }
        }
    }

    AnimatedContent(
        targetState = selectedCategory,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                fadeIn(tween(160)) togetherWith fadeOut(tween(110))
            }
        },
        label = "unlockActionBar",
    ) { activeCategory ->
        if (activeCategory == null) {
            val lockInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    if (actionSubmitted) return@Button
                    actionSubmitted = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    callbacks.onLockRequested()
                },
                interactionSource = lockInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .pressScale(lockInteraction, reduceMotion),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CompleteContainerDark,
                    contentColor = OnCompleteContainerDark,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Lock phone",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val lockInteraction = remember { MutableInteractionSource() }
                FilledTonalButton(
                    onClick = {
                        if (actionSubmitted) return@FilledTonalButton
                        actionSubmitted = true
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        callbacks.onLockRequested()
                    },
                    interactionSource = lockInteraction,
                    modifier = Modifier
                        .weight(0.92f)
                        .heightIn(min = 50.dp)
                        .pressScale(lockInteraction, reduceMotion),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = "Lock phone",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                val startInteraction = remember { MutableInteractionSource() }
                val primaryLabel = if (activeCategory.friction.hasFriction) {
                    "Continue · ${selectedMinutes}m"
                } else {
                    "Start · ${selectedMinutes}m"
                }
                Button(
                    onClick = { submitSelection(activeCategory) },
                    interactionSource = startInteraction,
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 50.dp)
                        .pressScale(startInteraction, reduceMotion),
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge.merge(TabularStyle),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryGridTile(
    category: PurposeCategory,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasFriction = category.friction.hasFriction
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(160),
        label = "tileBg",
    )

    Surface(
        modifier = modifier
            .heightIn(min = 66.dp)
            .pressScale(interactionSource, reduceMotion)
            .clip(RoundedCornerShape(16.dp))
            .semantics { selected = isSelected }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            CategoryIconBadge(
                categoryId = category.id,
                emoji = category.emoji,
                containerColor = when {
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    hasFriction -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentTint = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    hasFriction -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                size = 32.dp,
                cornerRadius = 9.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = category.name,
                    fontSize = 13.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = "${category.defaultMinutes}m",
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        style = TabularStyle,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                    if (hasFriction) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                                    },
                                ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullWidthCategoryTile(
    category: PurposeCategory,
    isSelected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val hasFriction = category.friction.hasFriction
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(160),
        label = "wideTileBg",
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .pressScale(interactionSource, reduceMotion)
            .clip(RoundedCornerShape(16.dp))
            .semantics { selected = isSelected }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CategoryIconBadge(
                categoryId = category.id,
                emoji = category.emoji,
                containerColor = when {
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    hasFriction -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentTint = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    hasFriction -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                size = 32.dp,
                cornerRadius = 9.dp,
            )
            Text(
                text = category.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hasFriction) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)),
                    )
                }
                Text(
                    text = "${category.defaultMinutes}m",
                    fontSize = 12.5.sp,
                    style = TabularStyle,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FrictionPromptContent(
    state: GateUiState.FrictionPrompt,
    callbacks: GateOverlayCallbacks,
    reduceMotion: Boolean,
) {
    val friction = state.category.friction
    var waitRemaining by remember { mutableIntStateOf(friction.waitSeconds.coerceAtLeast(0)) }
    var gibberishInput by remember { mutableStateOf("") }
    var reasonInput by remember { mutableStateOf(state.customReason.orEmpty()) }
    var actionSubmitted by remember(state) { mutableStateOf(false) }

    val reasonBringIntoView = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    if (friction.waitSeconds > 0) {
        LaunchedEffect(friction.waitSeconds) {
            val endElapsed = SystemClock.elapsedRealtime() + friction.waitSeconds * 1000L
            while (true) {
                val remMs = endElapsed - SystemClock.elapsedRealtime()
                if (remMs <= 0L) {
                    waitRemaining = 0
                    break
                }
                val nextWholeSec = ((remMs + 999L) / 1000L).toInt()
                waitRemaining = nextWholeSec
                val stepMs = (remMs - (nextWholeSec - 1) * 1000L).coerceIn(50L, 1000L)
                delay(stepMs)
            }
        }
    }

    val waitDone = waitRemaining <= 0
    val gibberishRequired = friction.gibberishLength > 0 && state.gibberishTarget.isNotEmpty()
    val gibberishMatched = !gibberishRequired ||
        FrictionValidator.isGibberishMatch(state.gibberishTarget, gibberishInput)

    val reasonRequired = friction.minReasonChars > 0
    val reasonValidation = if (reasonRequired) {
        FrictionValidator.validateReason(reasonInput, friction.minReasonChars)
    } else {
        null
    }
    val reasonValid = reasonValidation?.isValid ?: true
    val canContinue = waitDone && gibberishMatched && reasonValid

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = {
                if (!actionSubmitted) {
                    callbacks.onBackFromFriction()
                }
            },
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryIconBadge(
                    categoryId = state.category.id,
                    emoji = state.category.emoji,
                    size = 22.dp,
                    cornerRadius = 6.dp,
                )
                Text(
                    text = "${state.category.name} · ${formatCompactDuration(state.durationSeconds)}",
                    style = MaterialTheme.typography.labelMedium.merge(TabularStyle),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    Text(
        text = if (state.mode == FrictionMode.EXTENSION) "Confirm extension" else "Take a pause",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )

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
                    size = 56.dp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (waitDone) {
                            "Wait complete"
                        } else {
                            "Take a ${friction.waitSeconds}s breath"
                        },
                        style = MaterialTheme.typography.titleMedium.merge(TabularStyle),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val unit = if (waitRemaining == 1) "second" else "seconds"
                    val verb = if (state.mode == FrictionMode.EXTENSION) "extending" else "unlocking"
                    Text(
                        text = if (waitDone) {
                            "You waited ${friction.waitSeconds}s."
                        } else {
                            "Wait $waitRemaining $unit before $verb."
                        },
                        style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (gibberishRequired) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Type verification code (paste off)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${gibberishInput.length}/${state.gibberishTarget.length}",
                    style = MaterialTheme.typography.labelSmall.merge(TabularStyle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
            ) {
                Text(
                    text = state.gibberishTarget,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp, horizontal = 14.dp),
                    textAlign = TextAlign.Center,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 22.sp,
                    letterSpacing = 3.sp,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            CompositionLocalProvider(LocalTextToolbar provides NoPasteTextToolbar) {
                OutlinedTextField(
                    value = gibberishInput,
                    onValueChange = { newText ->
                        // Reject clipboard paste jumps while allowing key-by-key typing and deletion.
                        if (newText.length - gibberishInput.length <= 1) {
                            gibberishInput = newText.uppercase().take(state.gibberishTarget.length + 4)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Enter code") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = if (gibberishMatched) {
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
                            text = if (gibberishMatched) {
                                "Code matches"
                            } else {
                                "Dashes optional; type manually"
                            },
                            color = if (gibberishMatched) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    },
                )
            }
        }
    }

    if (reasonRequired) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Write a genuine reason",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${reasonInput.trim().length} / ${friction.minReasonChars} chars",
                    style = MaterialTheme.typography.labelSmall.merge(TabularStyle),
                    color = if (reasonValid) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            CompositionLocalProvider(LocalTextToolbar provides NoPasteTextToolbar) {
                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { newText ->
                        reasonInput = newText.take(240)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(reasonBringIntoView)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                coroutineScope.launch {
                                    delay(180L)
                                    reasonBringIntoView.bringIntoView()
                                }
                            }
                        },
                    label = { Text("Specific purpose") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    isError = reasonInput.isNotEmpty() && !reasonValid,
                    supportingText = {
                        val msg = if (reasonValid) {
                            "Reason accepted"
                        } else {
                            reasonValidation?.errorMessage ?: ""
                        }
                        Text(
                            text = msg,
                            color = if (reasonValid) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    },
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val lockInteraction = remember { MutableInteractionSource() }
        FilledTonalButton(
            onClick = {
                if (actionSubmitted) return@FilledTonalButton
                actionSubmitted = true
                callbacks.onLockRequested()
            },
            interactionSource = lockInteraction,
            modifier = Modifier
                .weight(0.92f)
                .heightIn(min = 50.dp)
                .pressScale(lockInteraction, reduceMotion),
            shape = CircleShape,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = "Lock phone",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val unlockInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = {
                if (actionSubmitted) return@Button
                actionSubmitted = true
                callbacks.onFrictionCompleted(
                    if (reasonRequired) reasonInput.trim() else state.customReason,
                )
            },
            enabled = canContinue,
            interactionSource = unlockInteraction,
            modifier = Modifier
                .weight(1.15f)
                .heightIn(min = 50.dp)
                .pressScale(unlockInteraction, reduceMotion),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = if (state.mode == FrictionMode.EXTENSION) "Extend" else "Unlock",
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TimeUpPromptContent(
    state: GateUiState.TimeUpPrompt,
    callbacks: GateOverlayCallbacks,
    reduceMotion: Boolean,
) {
    var extendMinutes by remember(state.session.id) { mutableIntStateOf(5) }
    var actionSubmitted by remember(state) { mutableStateOf(false) }
    val requiresFriction = state.category?.requireFrictionOnExtend == true &&
        state.category.friction.hasFriction

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Time's up",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CategoryIconBadge(
                categoryId = state.session.categoryId,
                emoji = state.session.emoji,
                size = 24.dp,
                cornerRadius = 7.dp,
            )
            Text(
                text = "${state.session.categoryName} · ${formatCompactDuration(state.session.totalUsedSeconds)} used",
                style = MaterialTheme.typography.bodyMedium.merge(TabularStyle),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!state.session.customReason.isNullOrBlank()) {
            Text(
                text = "\"${state.session.customReason}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    val lockInteraction = remember { MutableInteractionSource() }
    Button(
        onClick = {
            if (actionSubmitted) return@Button
            actionSubmitted = true
            callbacks.onLockRequested()
        },
        interactionSource = lockInteraction,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .pressScale(lockInteraction, reduceMotion),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = CompleteContainerDark,
            contentColor = OnCompleteContainerDark,
        ),
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Lock phone", style = MaterialTheme.typography.labelLarge)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Need more time?",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OverlayStepperButton(
                        icon = Icons.Rounded.Remove,
                        contentDescription = "Decrease extension minutes",
                        enabled = extendMinutes > 1,
                        reduceMotion = reduceMotion,
                        onClick = { extendMinutes = (extendMinutes - 1).coerceAtLeast(1) },
                    )
                    Text(
                        text = "+${extendMinutes}m",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = TabularStyle,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 42.dp),
                    )
                    OverlayStepperButton(
                        icon = Icons.Rounded.Add,
                        contentDescription = "Increase extension minutes",
                        enabled = extendMinutes < 60,
                        reduceMotion = reduceMotion,
                        onClick = { extendMinutes = (extendMinutes + 1).coerceAtMost(60) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(2, 5, 10, 15).forEach { mins ->
                    ExtendPresetChip(
                        label = "+${mins}m",
                        selected = extendMinutes == mins,
                        reduceMotion = reduceMotion,
                        onClick = { extendMinutes = mins },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (requiresFriction) {
                Text(
                    text = "Extending this category requires a friction check.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            val extendInteraction = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = {
                    if (actionSubmitted) return@FilledTonalButton
                    actionSubmitted = true
                    callbacks.onExtendSelected(extendMinutes * 60)
                },
                interactionSource = extendInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(extendInteraction, reduceMotion),
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Text(
                    text = "Extend by +${extendMinutes}m",
                    style = MaterialTheme.typography.labelLarge.merge(TabularStyle),
                )
            }
        }
    }
}

@Composable
private fun DurationChip(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(interactionSource, reduceMotion)
            .clip(RoundedCornerShape(12.dp))
            .semantics { this.selected = selected }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
        },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                style = TabularStyle,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ExtendPresetChip(
    label: String,
    selected: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(interactionSource, reduceMotion)
            .clip(RoundedCornerShape(12.dp))
            .semantics { this.selected = selected }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
        },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                style = TabularStyle,
                color = if (selected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OverlayStepperButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    reduceMotion: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .pressScale(interactionSource, reduceMotion)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = CircleShape,
            color = if (enabled) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)
            },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                    },
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private fun formatCompactDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    return if (safe < 60) {
        "${safe}s"
    } else if (safe % 60 == 0) {
        "${safe / 60}m"
    } else {
        "${safe / 60}m ${safe % 60}s"
    }
}
