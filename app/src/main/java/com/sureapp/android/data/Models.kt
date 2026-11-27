package com.sureapp.android.data

import kotlinx.serialization.Serializable

/**
 * Configurable friction rules enforced before unlocking a category or extending a session.
 */
@Serializable
data class FrictionConfig(
    val waitSeconds: Int = 0,
    val gibberishLength: Int = 0,
    val minReasonChars: Int = 0,
) {
    val hasFriction: Boolean
        get() = waitSeconds > 0 || gibberishLength > 0 || minReasonChars > 0
}

/**
 * User-selectable unlock intent category with preset durations and friction settings.
 */
@Serializable
data class PurposeCategory(
    val id: String,
    val name: String,
    val emoji: String,
    val defaultMinutes: Int,
    val presetMinutes: List<Int>,
    val friction: FrictionConfig = FrictionConfig(),
    val requireFrictionOnExtend: Boolean = false,
    val isCustomPurpose: Boolean = false,
)

/**
 * Controls what happens if the user locks and unlocks the phone while a session timer is still active.
 */
@Serializable
enum class UnlockBehavior {
    RESUME_ACTIVE,
    ALWAYS_ASK,
    GRACE_PERIOD_15S,
}

@Serializable
data class AppSettings(
    val unlockBehavior: UnlockBehavior = UnlockBehavior.RESUME_ACTIVE,
    val showCountdownNotification: Boolean = true,
    val ignoreDuringCalls: Boolean = true,
    val pauseFriction: FrictionConfig = FrictionConfig(waitSeconds = 20),
    val pausedUntilEpochMs: Long = 0L,
)

@Serializable
enum class SessionOutcome {
    COMPLETED,
    LOCKED_IMMEDIATELY,
    EXTENDED_THEN_LOCKED,
    ENDED_EARLY,
}

@Serializable
data class SessionRecord(
    val id: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long,
    val categoryName: String,
    val emoji: String,
    val customReason: String? = null,
    val plannedSeconds: Int,
    val extendedSeconds: Int = 0,
    val extensionsCount: Int = 0,
    val outcome: SessionOutcome,
    val usedElapsedSeconds: Int? = null,
) {
    val effectiveUsedSeconds: Int
        get() = when (outcome) {
            SessionOutcome.LOCKED_IMMEDIATELY -> 0
            SessionOutcome.ENDED_EARLY -> {
                val raw = usedElapsedSeconds?.toLong()
                    ?: ((endedAtEpochMs - startedAtEpochMs) / 1000L)
                raw.coerceIn(0L, (plannedSeconds + extendedSeconds).toLong()).toInt()
            }
            SessionOutcome.COMPLETED, SessionOutcome.EXTENDED_THEN_LOCKED ->
                plannedSeconds + extendedSeconds
        }
}

@Serializable
data class ActiveSession(
    val id: String,
    val categoryId: String,
    val categoryName: String,
    val emoji: String,
    val customReason: String?,
    val startedAtEpochMs: Long,
    val startElapsedMs: Long,
    val endElapsedMs: Long,
    val plannedSeconds: Int,
    val extendedSeconds: Int = 0,
    val extensionsCount: Int = 0,
    val friction: FrictionConfig = FrictionConfig(),
    val requireFrictionOnExtend: Boolean = false,
) {
    val totalUsedSeconds: Int
        get() = plannedSeconds + extendedSeconds

    fun remainingSecondsAt(nowElapsedMs: Long): Int =
        ((endElapsedMs - nowElapsedMs).coerceAtLeast(0L) + 999L).div(1000L).toInt()
}
