package com.sureapp.android.domain

import com.sureapp.android.data.ActiveSession
import com.sureapp.android.data.AppSettings
import com.sureapp.android.data.PurposeCategory
import com.sureapp.android.data.SessionOutcome
import com.sureapp.android.data.SessionRecord
import com.sureapp.android.data.UnlockBehavior
import java.util.UUID

enum class FrictionMode {
    INITIAL_UNLOCK,
    EXTENSION,
}

sealed interface GateUiState {
    data object Hidden : GateUiState

    data class UnlockPrompt(
        val categories: List<PurposeCategory>,
        val isTestMode: Boolean = false,
    ) : GateUiState

    data class FrictionPrompt(
        val mode: FrictionMode,
        val category: PurposeCategory,
        val durationSeconds: Int,
        val customReason: String?,
        val gibberishTarget: String,
        val isTestMode: Boolean = false,
    ) : GateUiState

    data class TimeUpPrompt(
        val session: ActiveSession,
        val category: PurposeCategory?,
    ) : GateUiState
}

sealed interface SessionSideEffect {
    data class ScheduleExpiry(val endElapsedMs: Long) : SessionSideEffect
    data object CancelExpiry : SessionSideEffect
    data class UpdateNotification(val session: ActiveSession) : SessionSideEffect
    data object CancelNotification : SessionSideEffect
    data class RecordSession(val record: SessionRecord) : SessionSideEffect
    data object LockScreen : SessionSideEffect
}

data class SessionState(
    val gateState: GateUiState = GateUiState.Hidden,
    val activeSession: ActiveSession? = null,
    val lastScreenOffElapsedMs: Long? = null,
    val lastUnlockHandledElapsedMs: Long? = null,
)

data class TransitionResult(
    val state: SessionState,
    val sideEffects: List<SessionSideEffect> = emptyList(),
)

/**
 * Pure, deterministic state machine governing unlock gating, friction flows, active session timers,
 * and Time's Up extend-or-lock transitions.
 */
class SessionStateMachine(
    private val gibberishGenerator: (Int) -> String = { FrictionValidator.generateGibberish(it) },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    fun onPhoneUnlocked(
        state: SessionState,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        isCallActive: Boolean,
        settings: AppSettings,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        // Never clobber an already visible gate (e.g. duplicate or late unlock/screen-on broadcasts).
        if (state.gateState !is GateUiState.Hidden) {
            return TransitionResult(state)
        }
        if (settings.ignoreDuringCalls && isCallActive) {
            return TransitionResult(state)
        }
        if (settings.pausedUntilEpochMs > nowEpochMs) {
            return TransitionResult(state)
        }

        val effects = mutableListOf<SessionSideEffect>()
        val existing = state.activeSession

        if (existing != null) {
            if (nowElapsedMs >= existing.endElapsedMs) {
                effects += SessionSideEffect.CancelExpiry
                effects += SessionSideEffect.CancelNotification
                effects += SessionSideEffect.RecordSession(
                    buildRecord(
                        session = existing,
                        endedAtEpochMs = nowEpochMs,
                        outcome = if (existing.extensionsCount > 0) {
                            SessionOutcome.EXTENDED_THEN_LOCKED
                        } else {
                            SessionOutcome.COMPLETED
                        },
                    ),
                )
            } else {
                val shouldResume = when (settings.unlockBehavior) {
                    UnlockBehavior.RESUME_ACTIVE -> true
                    UnlockBehavior.ALWAYS_ASK -> false
                    UnlockBehavior.GRACE_PERIOD_15S -> {
                        val offAt = state.lastScreenOffElapsedMs
                        offAt != null && (nowElapsedMs - offAt) in 0L..GRACE_PERIOD_MS
                    }
                }
                if (shouldResume) {
                    return TransitionResult(
                        state.copy(lastUnlockHandledElapsedMs = nowElapsedMs),
                    )
                }
                effects += SessionSideEffect.CancelExpiry
                effects += SessionSideEffect.CancelNotification
                effects += SessionSideEffect.RecordSession(
                    buildRecord(existing, nowEpochMs, SessionOutcome.ENDED_EARLY, nowElapsedMs),
                )
            }
        }

        return TransitionResult(
            state = state.copy(
                gateState = GateUiState.UnlockPrompt(categories = categories, isTestMode = false),
                activeSession = null,
                lastUnlockHandledElapsedMs = nowElapsedMs,
            ),
            sideEffects = effects,
        )
    }

    fun onTestGateRequested(
        state: SessionState,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        return TransitionResult(
            state = state.copy(
                gateState = GateUiState.UnlockPrompt(categories = categories, isTestMode = true),
            ),
        )
    }

    fun onDebugShortSession(
        state: SessionState,
        category: PurposeCategory,
        durationSeconds: Int,
        customReason: String?,
        nowElapsedMs: Long,
        nowEpochMs: Long,
    ): TransitionResult {
        if (state.gateState !is GateUiState.Hidden) return TransitionResult(state)
        val safeDuration = durationSeconds.coerceAtLeast(1)
        val cleanReason = customReason?.trim()?.takeIf { it.isNotEmpty() }
        return startNewSession(
            state = state,
            category = category,
            durationSeconds = safeDuration,
            customReason = cleanReason,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
        )
    }

    fun onCategoryAndDurationSelected(
        state: SessionState,
        category: PurposeCategory,
        durationSeconds: Int,
        customReason: String?,
        nowElapsedMs: Long,
        nowEpochMs: Long,
    ): TransitionResult {
        val prompt = state.gateState as? GateUiState.UnlockPrompt ?: return TransitionResult(state)
        val safeDuration = durationSeconds.coerceAtLeast(1)
        val cleanReason = customReason?.trim()?.takeIf { it.isNotEmpty() }
        val isTestMode = prompt.isTestMode

        if (category.friction.hasFriction) {
            val gibberish = if (category.friction.gibberishLength > 0) {
                gibberishGenerator(category.friction.gibberishLength)
            } else {
                ""
            }
            return TransitionResult(
                state = state.copy(
                    gateState = GateUiState.FrictionPrompt(
                        mode = FrictionMode.INITIAL_UNLOCK,
                        category = category,
                        durationSeconds = safeDuration,
                        customReason = cleanReason,
                        gibberishTarget = gibberish,
                        isTestMode = isTestMode,
                    ),
                ),
            )
        }

        if (isTestMode) {
            // Test mode previews the gate without clobbering any active session or history.
            return TransitionResult(state = state.copy(gateState = GateUiState.Hidden))
        }

        return startNewSession(
            state = state,
            category = category,
            durationSeconds = safeDuration,
            customReason = cleanReason,
            nowElapsedMs = nowElapsedMs,
            nowEpochMs = nowEpochMs,
        )
    }

    fun onBackFromFriction(
        state: SessionState,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        val prompt = state.gateState as? GateUiState.FrictionPrompt ?: return TransitionResult(state)
        return when (prompt.mode) {
            FrictionMode.INITIAL_UNLOCK -> TransitionResult(
                state.copy(
                    gateState = GateUiState.UnlockPrompt(
                        categories = categories,
                        isTestMode = prompt.isTestMode,
                    ),
                ),
            )

            FrictionMode.EXTENSION -> {
                val active = state.activeSession
                if (active != null) {
                    TransitionResult(
                        state.copy(
                            gateState = GateUiState.TimeUpPrompt(
                                session = active,
                                category = prompt.category,
                            ),
                        ),
                    )
                } else {
                    TransitionResult(state.copy(gateState = GateUiState.Hidden))
                }
            }
        }
    }

    fun onFrictionCompleted(
        state: SessionState,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        customReason: String? = null,
    ): TransitionResult {
        val prompt = state.gateState as? GateUiState.FrictionPrompt ?: return TransitionResult(state)
        val resolvedReason = customReason?.trim()?.takeIf { it.isNotEmpty() } ?: prompt.customReason

        if (prompt.isTestMode) {
            // Test mode completes cleanly without replacing an active session or writing history.
            return TransitionResult(state = state.copy(gateState = GateUiState.Hidden))
        }

        return when (prompt.mode) {
            FrictionMode.INITIAL_UNLOCK -> startNewSession(
                state = state,
                category = prompt.category,
                durationSeconds = prompt.durationSeconds,
                customReason = resolvedReason,
                nowElapsedMs = nowElapsedMs,
                nowEpochMs = nowEpochMs,
            )

            FrictionMode.EXTENSION -> extendActiveSession(
                state = state,
                extraSeconds = prompt.durationSeconds,
                nowElapsedMs = nowElapsedMs,
                updatedReason = resolvedReason,
            )
        }
    }

    fun onTimerExpired(
        state: SessionState,
        isScreenOn: Boolean,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        categories: List<PurposeCategory>,
        isCallActive: Boolean = false,
        settings: AppSettings = AppSettings(),
    ): TransitionResult {
        val active = state.activeSession ?: return TransitionResult(state)
        // Ignore stale alarms belonging to a session that was already extended or replaced.
        if (nowElapsedMs + EXPIRY_TOLERANCE_MS < active.endElapsedMs) {
            return TransitionResult(state)
        }

        val suppressPopup = !isScreenOn ||
            (settings.ignoreDuringCalls && isCallActive) ||
            settings.pausedUntilEpochMs > nowEpochMs

        if (suppressPopup) {
            return finalizeActiveWithoutLock(state, nowEpochMs)
        }

        // Never clobber an already visible TimeUpPrompt or ongoing extension friction challenge.
        if (state.gateState is GateUiState.TimeUpPrompt ||
            (state.gateState is GateUiState.FrictionPrompt && state.gateState.mode == FrictionMode.EXTENSION)
        ) {
            return TransitionResult(state)
        }

        val matchingCategory = categories.find { it.id == active.categoryId } ?: snapshotCategory(active)
        return TransitionResult(
            state = state.copy(
                gateState = GateUiState.TimeUpPrompt(
                    session = active,
                    category = matchingCategory,
                ),
            ),
            sideEffects = listOf(SessionSideEffect.CancelNotification),
        )
    }

    fun onExtendSelected(
        state: SessionState,
        extraSeconds: Int,
        nowElapsedMs: Long,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        val prompt = state.gateState as? GateUiState.TimeUpPrompt ?: return TransitionResult(state)
        val safeExtra = extraSeconds.coerceAtLeast(1)
        val liveCategory = categories.find { it.id == prompt.session.categoryId }
        val category = liveCategory ?: prompt.category ?: snapshotCategory(prompt.session)

        if (category.requireFrictionOnExtend && category.friction.hasFriction) {
            val gibberish = if (category.friction.gibberishLength > 0) {
                gibberishGenerator(category.friction.gibberishLength)
            } else {
                ""
            }
            return TransitionResult(
                state = state.copy(
                    gateState = GateUiState.FrictionPrompt(
                        mode = FrictionMode.EXTENSION,
                        category = category,
                        durationSeconds = safeExtra,
                        customReason = prompt.session.customReason,
                        gibberishTarget = gibberish,
                        isTestMode = false,
                    ),
                ),
            )
        }

        return extendActiveSession(
            state = state,
            extraSeconds = safeExtra,
            nowElapsedMs = nowElapsedMs,
        )
    }

    fun onLockRequested(
        state: SessionState,
        nowEpochMs: Long,
        nowElapsedMs: Long? = null,
    ): TransitionResult {
        return when (val gate = state.gateState) {
            is GateUiState.UnlockPrompt -> {
                val effects = mutableListOf<SessionSideEffect>()
                if (!gate.isTestMode) {
                    effects += SessionSideEffect.RecordSession(
                        SessionRecord(
                            id = idGenerator(),
                            startedAtEpochMs = nowEpochMs,
                            endedAtEpochMs = nowEpochMs,
                            categoryName = "Resisted Unlock",
                            emoji = "🛡️",
                            customReason = null,
                            plannedSeconds = 0,
                            outcome = SessionOutcome.LOCKED_IMMEDIATELY,
                        ),
                    )
                }
                effects += SessionSideEffect.LockScreen
                TransitionResult(state.copy(gateState = GateUiState.Hidden), effects)
            }

            is GateUiState.FrictionPrompt -> {
                if (gate.mode == FrictionMode.INITIAL_UNLOCK) {
                    val effects = mutableListOf<SessionSideEffect>()
                    if (!gate.isTestMode) {
                        effects += SessionSideEffect.RecordSession(
                            SessionRecord(
                                id = idGenerator(),
                                startedAtEpochMs = nowEpochMs,
                                endedAtEpochMs = nowEpochMs,
                                categoryName = "${gate.category.name} (Resisted)",
                                emoji = gate.category.emoji,
                                customReason = gate.customReason,
                                plannedSeconds = 0,
                                outcome = SessionOutcome.LOCKED_IMMEDIATELY,
                            ),
                        )
                    }
                    effects += SessionSideEffect.LockScreen
                    TransitionResult(state.copy(gateState = GateUiState.Hidden), effects)
                } else {
                    finalizeActiveAndLock(state, nowEpochMs, isEarlyEnd = false, nowElapsedMs = nowElapsedMs)
                }
            }

            is GateUiState.TimeUpPrompt ->
                finalizeActiveAndLock(state, nowEpochMs, isEarlyEnd = false, nowElapsedMs = nowElapsedMs)

            is GateUiState.Hidden -> {
                if (state.activeSession != null) {
                    finalizeActiveAndLock(state, nowEpochMs, isEarlyEnd = true, nowElapsedMs = nowElapsedMs)
                } else {
                    // Rapid double-tap after gate already hid must not re-fire LockScreen.
                    TransitionResult(state)
                }
            }
        }
    }

    fun onScreenOff(
        state: SessionState,
        nowElapsedMs: Long,
        nowEpochMs: Long,
    ): TransitionResult {
        val withOff = state.copy(lastScreenOffElapsedMs = nowElapsedMs)
        return when (val gate = state.gateState) {
            is GateUiState.UnlockPrompt -> TransitionResult(withOff.copy(gateState = GateUiState.Hidden))
            is GateUiState.FrictionPrompt -> {
                if (gate.mode == FrictionMode.INITIAL_UNLOCK) {
                    TransitionResult(withOff.copy(gateState = GateUiState.Hidden))
                } else {
                    finalizeActiveWithoutLock(withOff, nowEpochMs)
                }
            }

            is GateUiState.TimeUpPrompt -> finalizeActiveWithoutLock(withOff, nowEpochMs)
            is GateUiState.Hidden -> TransitionResult(withOff)
        }
    }

    fun onPaused(
        state: SessionState,
        nowEpochMs: Long,
        nowElapsedMs: Long? = null,
    ): TransitionResult {
        val effects = mutableListOf<SessionSideEffect>()
        val active = state.activeSession
        if (active != null) {
            effects += SessionSideEffect.CancelExpiry
            effects += SessionSideEffect.CancelNotification
            effects += SessionSideEffect.RecordSession(
                buildRecord(active, nowEpochMs, SessionOutcome.ENDED_EARLY, nowElapsedMs),
            )
        }
        return TransitionResult(
            state = state.copy(gateState = GateUiState.Hidden, activeSession = null),
            sideEffects = effects,
        )
    }

    fun onCallStarted(
        state: SessionState,
        nowEpochMs: Long,
        settings: AppSettings,
    ): TransitionResult {
        if (!settings.ignoreDuringCalls) return TransitionResult(state)
        return when (val gate = state.gateState) {
            is GateUiState.UnlockPrompt -> TransitionResult(state.copy(gateState = GateUiState.Hidden))
            is GateUiState.FrictionPrompt -> {
                if (gate.mode == FrictionMode.INITIAL_UNLOCK) {
                    TransitionResult(state.copy(gateState = GateUiState.Hidden))
                } else {
                    finalizeActiveWithoutLock(state, nowEpochMs)
                }
            }

            is GateUiState.TimeUpPrompt -> finalizeActiveWithoutLock(state, nowEpochMs)
            is GateUiState.Hidden -> TransitionResult(state)
        }
    }

    fun onServiceInterrupted(state: SessionState): TransitionResult {
        if (state.gateState is GateUiState.Hidden) return TransitionResult(state)
        return TransitionResult(state.copy(gateState = GateUiState.Hidden))
    }

    fun onLockFailed(
        state: SessionState,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        if (state.gateState is GateUiState.Hidden && state.activeSession == null) {
            return TransitionResult(
                state.copy(
                    gateState = GateUiState.UnlockPrompt(
                        categories = categories,
                        isTestMode = false,
                    ),
                ),
            )
        }
        return TransitionResult(state)
    }

    fun onRestorePersistedSession(
        persisted: ActiveSession,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        isScreenOn: Boolean,
        isCallActive: Boolean,
        settings: AppSettings,
        categories: List<PurposeCategory>,
    ): TransitionResult {
        // Device reboot resets elapsedRealtime; finalize using wall-clock span in that case.
        if (nowElapsedMs < persisted.startElapsedMs) {
            val wallUsedSec = ((nowEpochMs - persisted.startedAtEpochMs).coerceAtLeast(0L) / 1000L)
                .coerceIn(0L, persisted.totalUsedSeconds.toLong())
                .toInt()
            val outcome = when {
                nowEpochMs >= persisted.startedAtEpochMs + persisted.totalUsedSeconds * 1000L -> {
                    if (persisted.extensionsCount > 0) {
                        SessionOutcome.EXTENDED_THEN_LOCKED
                    } else {
                        SessionOutcome.COMPLETED
                    }
                }
                else -> SessionOutcome.ENDED_EARLY
            }
            return TransitionResult(
                state = SessionState(),
                sideEffects = listOf(
                    SessionSideEffect.CancelExpiry,
                    SessionSideEffect.CancelNotification,
                    SessionSideEffect.RecordSession(
                        SessionRecord(
                            id = persisted.id,
                            startedAtEpochMs = persisted.startedAtEpochMs,
                            endedAtEpochMs = nowEpochMs,
                            categoryName = persisted.categoryName,
                            emoji = persisted.emoji,
                            customReason = persisted.customReason,
                            plannedSeconds = persisted.plannedSeconds,
                            extendedSeconds = persisted.extendedSeconds,
                            extensionsCount = persisted.extensionsCount,
                            outcome = outcome,
                            usedElapsedSeconds = if (outcome == SessionOutcome.ENDED_EARLY) wallUsedSec else null,
                        ),
                    ),
                ),
            )
        }

        val restoredState = SessionState(activeSession = persisted)
        if (nowElapsedMs >= persisted.endElapsedMs) {
            return onTimerExpired(
                state = restoredState,
                isScreenOn = isScreenOn,
                nowElapsedMs = nowElapsedMs,
                nowEpochMs = nowEpochMs,
                categories = categories,
                isCallActive = isCallActive,
                settings = settings,
            )
        }

        return TransitionResult(
            state = restoredState,
            sideEffects = listOf(
                SessionSideEffect.ScheduleExpiry(persisted.endElapsedMs),
                SessionSideEffect.UpdateNotification(persisted),
            ),
        )
    }

    private fun startNewSession(
        state: SessionState,
        category: PurposeCategory,
        durationSeconds: Int,
        customReason: String?,
        nowElapsedMs: Long,
        nowEpochMs: Long,
    ): TransitionResult {
        val effects = mutableListOf<SessionSideEffect>()
        val previous = state.activeSession
        if (previous != null) {
            effects += SessionSideEffect.CancelExpiry
            effects += SessionSideEffect.RecordSession(
                buildRecord(previous, nowEpochMs, SessionOutcome.ENDED_EARLY, nowElapsedMs),
            )
        }

        val endElapsedMs = nowElapsedMs + durationSeconds * 1000L
        val session = ActiveSession(
            id = idGenerator(),
            categoryId = category.id,
            categoryName = category.name,
            emoji = category.emoji,
            customReason = customReason,
            startedAtEpochMs = nowEpochMs,
            startElapsedMs = nowElapsedMs,
            endElapsedMs = endElapsedMs,
            plannedSeconds = durationSeconds,
            friction = category.friction,
            requireFrictionOnExtend = category.requireFrictionOnExtend,
        )
        effects += SessionSideEffect.ScheduleExpiry(endElapsedMs)
        effects += SessionSideEffect.UpdateNotification(session)

        return TransitionResult(
            state = state.copy(
                gateState = GateUiState.Hidden,
                activeSession = session,
            ),
            sideEffects = effects,
        )
    }

    private fun extendActiveSession(
        state: SessionState,
        extraSeconds: Int,
        nowElapsedMs: Long,
        updatedReason: String? = null,
    ): TransitionResult {
        val existing = state.activeSession ?: return TransitionResult(state.copy(gateState = GateUiState.Hidden))
        val newEndElapsedMs = nowElapsedMs + extraSeconds * 1000L
        val updated = existing.copy(
            endElapsedMs = newEndElapsedMs,
            extendedSeconds = existing.extendedSeconds + extraSeconds,
            extensionsCount = existing.extensionsCount + 1,
            customReason = updatedReason ?: existing.customReason,
        )
        return TransitionResult(
            state = state.copy(
                gateState = GateUiState.Hidden,
                activeSession = updated,
            ),
            sideEffects = listOf(
                SessionSideEffect.ScheduleExpiry(newEndElapsedMs),
                SessionSideEffect.UpdateNotification(updated),
            ),
        )
    }

    private fun finalizeActiveAndLock(
        state: SessionState,
        nowEpochMs: Long,
        isEarlyEnd: Boolean,
        nowElapsedMs: Long? = null,
    ): TransitionResult {
        val effects = mutableListOf<SessionSideEffect>(
            SessionSideEffect.CancelExpiry,
            SessionSideEffect.CancelNotification,
        )
        val active = state.activeSession
        if (active != null) {
            val outcome = when {
                isEarlyEnd -> SessionOutcome.ENDED_EARLY
                active.extensionsCount > 0 -> SessionOutcome.EXTENDED_THEN_LOCKED
                else -> SessionOutcome.COMPLETED
            }
            effects += SessionSideEffect.RecordSession(
                buildRecord(active, nowEpochMs, outcome, nowElapsedMs),
            )
        }
        effects += SessionSideEffect.LockScreen
        return TransitionResult(
            state = state.copy(gateState = GateUiState.Hidden, activeSession = null),
            sideEffects = effects,
        )
    }

    private fun finalizeActiveWithoutLock(
        state: SessionState,
        nowEpochMs: Long,
    ): TransitionResult {
        val effects = mutableListOf<SessionSideEffect>(
            SessionSideEffect.CancelExpiry,
            SessionSideEffect.CancelNotification,
        )
        val active = state.activeSession
        if (active != null) {
            val outcome = if (active.extensionsCount > 0) {
                SessionOutcome.EXTENDED_THEN_LOCKED
            } else {
                SessionOutcome.COMPLETED
            }
            effects += SessionSideEffect.RecordSession(buildRecord(active, nowEpochMs, outcome))
        }
        return TransitionResult(
            state = state.copy(gateState = GateUiState.Hidden, activeSession = null),
            sideEffects = effects,
        )
    }

    private fun buildRecord(
        session: ActiveSession,
        endedAtEpochMs: Long,
        outcome: SessionOutcome,
        nowElapsedMs: Long? = null,
    ): SessionRecord {
        val monotonicUsed = if (
            outcome == SessionOutcome.ENDED_EARLY &&
            nowElapsedMs != null &&
            nowElapsedMs >= session.startElapsedMs
        ) {
            ((nowElapsedMs - session.startElapsedMs) / 1000L)
                .coerceIn(0L, session.totalUsedSeconds.toLong())
                .toInt()
        } else {
            null
        }
        return SessionRecord(
            id = session.id,
            startedAtEpochMs = session.startedAtEpochMs,
            endedAtEpochMs = endedAtEpochMs,
            categoryName = session.categoryName,
            emoji = session.emoji,
            customReason = session.customReason,
            plannedSeconds = session.plannedSeconds,
            extendedSeconds = session.extendedSeconds,
            extensionsCount = session.extensionsCount,
            outcome = outcome,
            usedElapsedSeconds = monotonicUsed,
        )
    }

    private fun snapshotCategory(session: ActiveSession): PurposeCategory =
        PurposeCategory(
            id = session.categoryId,
            name = session.categoryName,
            emoji = session.emoji,
            defaultMinutes = 5,
            presetMinutes = listOf(2, 5, 10),
            friction = session.friction,
            requireFrictionOnExtend = session.requireFrictionOnExtend,
        )

    companion object {
        private const val GRACE_PERIOD_MS = 15_000L
        private const val EXPIRY_TOLERANCE_MS = 500L
    }
}
