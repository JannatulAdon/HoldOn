package com.sureapp.android.domain

import com.sureapp.android.data.ActiveSession
import com.sureapp.android.data.AppSettings
import com.sureapp.android.data.DefaultCategories
import com.sureapp.android.data.FrictionConfig
import com.sureapp.android.data.SessionOutcome
import com.sureapp.android.data.UnlockBehavior
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateMachineTest {

    private val categories = DefaultCategories.defaults()
    private val reply = categories.first { it.id == "reply" }
    private val quickLook = categories.first { it.id == "quick_look" }
    private val justBored = categories.first { it.id == "just_bored" }
    private val somethingElse = categories.first { it.id == "something_else" }

    private fun newMachine(seqStart: Int = 1): SessionStateMachine {
        var seq = seqStart
        return SessionStateMachine(
            gibberishGenerator = { "K7X9-M4PQ" },
            idGenerator = { "id-${seq++}" },
        )
    }

    @Test
    fun `unlock when idle opens UnlockPrompt and late duplicate unlock does not clobber open gate`() {
        val sm = newMachine()
        val first = sm.onPhoneUnlocked(
            state = SessionState(),
            nowElapsedMs = 10_000L,
            nowEpochMs = 1_000_000L,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertTrue(first.state.gateState is GateUiState.UnlockPrompt)

        val friction = sm.onCategoryAndDurationSelected(
            first.state,
            justBored,
            durationSeconds = 300,
            customReason = null,
            nowElapsedMs = 11_000L,
            nowEpochMs = 1_001_000L,
        )
        assertTrue(friction.state.gateState is GateUiState.FrictionPrompt)

        // Even > 1s later, an unlock broadcast must not wipe out active FrictionPrompt
        val duplicateUnlock = sm.onPhoneUnlocked(
            state = friction.state,
            nowElapsedMs = 20_000L,
            nowEpochMs = 1_010_000L,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertTrue(duplicateUnlock.state.gateState is GateUiState.FrictionPrompt)
    }

    @Test
    fun `double-tap on UnlockPrompt or Lock button is safely ignored once Hidden`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state

        val firstStart = sm.onCategoryAndDurationSelected(unlocked, reply, 60, null, 2_000L, 2_000L)
        assertEquals(GateUiState.Hidden, firstStart.state.gateState)
        val firstSessionId = firstStart.state.activeSession?.id

        // Second rapid tap on Start when gateState is already Hidden must be a complete no-op
        val secondTap = sm.onCategoryAndDurationSelected(firstStart.state, reply, 60, null, 2_050L, 2_050L)
        assertEquals(firstSessionId, secondTap.state.activeSession?.id)
        assertTrue(secondTap.sideEffects.isEmpty())

        // Test mode double-tap must never start a real session
        val testGate = sm.onTestGateRequested(SessionState(), categories).state
        val firstTestTap = sm.onCategoryAndDurationSelected(testGate, reply, 60, null, 3_000L, 3_000L)
        assertEquals(GateUiState.Hidden, firstTestTap.state.gateState)
        val secondTestTap = sm.onCategoryAndDurationSelected(firstTestTap.state, reply, 60, null, 3_050L, 3_050L)
        assertNull(secondTestTap.state.activeSession)
        assertTrue(secondTestTap.sideEffects.isEmpty())

        // Double-tap on Lock phone when already Hidden and no activeSession must not re-fire LockScreen
        val lockOnce = sm.onLockRequested(unlocked, nowEpochMs = 4_000L, nowElapsedMs = 4_000L)
        assertTrue(lockOnce.sideEffects.contains(SessionSideEffect.LockScreen))
        val lockTwice = sm.onLockRequested(lockOnce.state, nowEpochMs = 4_050L, nowElapsedMs = 4_050L)
        assertTrue(lockTwice.sideEffects.isEmpty())
    }

    @Test
    fun `unlock is suppressed during active call or active pause`() {
        val sm = newMachine()
        val callRes = sm.onPhoneUnlocked(
            state = SessionState(),
            nowElapsedMs = 10_000L,
            nowEpochMs = 1_000_000L,
            isCallActive = true,
            settings = AppSettings(ignoreDuringCalls = true),
            categories = categories,
        )
        assertEquals(GateUiState.Hidden, callRes.state.gateState)

        val pausedRes = sm.onPhoneUnlocked(
            state = SessionState(),
            nowElapsedMs = 10_000L,
            nowEpochMs = 1_000_000L,
            isCallActive = false,
            settings = AppSettings(pausedUntilEpochMs = 1_060_000L),
            categories = categories,
        )
        assertEquals(GateUiState.Hidden, pausedRes.state.gateState)
    }

    @Test
    fun `unlock when activeSession already expired finalizes old session and prompts again`() {
        val sm = newMachine()
        val activeState = sm.onCategoryAndDurationSelected(
            state = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state,
            category = reply,
            durationSeconds = 60,
            customReason = null,
            nowElapsedMs = 2_000L,
            nowEpochMs = 2_000L,
        ).state

        val nextUnlock = sm.onPhoneUnlocked(
            state = activeState,
            nowElapsedMs = 80_000L,
            nowEpochMs = 80_000L,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertTrue(nextUnlock.state.gateState is GateUiState.UnlockPrompt)
        assertNull(nextUnlock.state.activeSession)
        assertTrue(nextUnlock.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.COMPLETED
        })
    }

    @Test
    fun `selecting friction category routes through FrictionPrompt and preserves customReason`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 10_000L, false, AppSettings(), categories).state

        val selected = sm.onCategoryAndDurationSelected(
            state = unlocked,
            category = somethingElse.copy(friction = FrictionConfig(minReasonChars = 15)),
            durationSeconds = 300,
            customReason = null,
            nowElapsedMs = 2_000L,
            nowEpochMs = 11_000L,
        )
        assertTrue(selected.state.gateState is GateUiState.FrictionPrompt)
        assertNull(selected.state.activeSession)

        val completed = sm.onFrictionCompleted(
            state = selected.state,
            nowElapsedMs = 15_000L,
            nowEpochMs = 24_000L,
            customReason = "  Check midterm exam room  ",
        )
        assertEquals(GateUiState.Hidden, completed.state.gateState)
        assertEquals("Check midterm exam room", completed.state.activeSession?.customReason)
        assertEquals(315_000L, completed.state.activeSession?.endElapsedMs)

        // Verify reason persists into recorded SessionRecord upon completion
        val expired = sm.onTimerExpired(
            completed.state,
            isScreenOn = false,
            nowElapsedMs = 315_000L,
            nowEpochMs = 324_000L,
            categories = categories,
        )
        val recorded = expired.sideEffects.filterIsInstance<SessionSideEffect.RecordSession>().single().record
        assertEquals("Check midterm exam room", recorded.customReason)
    }

    @Test
    fun `deleting active category still enforces extension friction via snapshot`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state
        val frictionGate = sm.onCategoryAndDurationSelected(unlocked, justBored, 60, null, 2_000L, 2_000L).state
        val activeState = sm.onFrictionCompleted(frictionGate, 37_000L, 37_000L).state

        // Simulate user deleting "just_bored" category before timer expires
        val reducedCategories = categories.filterNot { it.id == "just_bored" }
        val timeUp = sm.onTimerExpired(activeState, isScreenOn = true, nowElapsedMs = 97_000L, nowEpochMs = 97_000L, reducedCategories).state
        val extendAttempt = sm.onExtendSelected(timeUp, extraSeconds = 120, nowElapsedMs = 98_000L, categories = reducedCategories)

        assertTrue(extendAttempt.state.gateState is GateUiState.FrictionPrompt)
        assertEquals(FrictionMode.EXTENSION, (extendAttempt.state.gateState as GateUiState.FrictionPrompt).mode)
    }

    @Test
    fun `onServiceInterrupted resets gateState to Hidden while preserving activeSession`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state
        val activeState = sm.onCategoryAndDurationSelected(unlocked, reply, 60, null, 2_000L, 2_000L).state
        val timeUp = sm.onTimerExpired(activeState, true, 62_000L, 62_000L, categories).state

        val interrupted = sm.onServiceInterrupted(timeUp)
        assertEquals(GateUiState.Hidden, interrupted.state.gateState)
        assertEquals(activeState.activeSession, interrupted.state.activeSession)
    }

    @Test
    fun `onRestorePersistedSession handles active, expired, and post-reboot sessions`() {
        val sm = newMachine()
        val session = ActiveSession(
            id = "s-restore",
            categoryId = "quick_look",
            categoryName = "Quick look",
            emoji = "⚡",
            customReason = null,
            startedAtEpochMs = 100_000L,
            startElapsedMs = 10_000L,
            endElapsedMs = 70_000L,
            plannedSeconds = 60,
        )

        // Still running
        val live = sm.onRestorePersistedSession(
            persisted = session,
            nowElapsedMs = 30_000L,
            nowEpochMs = 120_000L,
            isScreenOn = true,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertEquals(session, live.state.activeSession)
        assertTrue(live.sideEffects.any { it is SessionSideEffect.ScheduleExpiry })
        assertTrue(live.sideEffects.any { it is SessionSideEffect.UpdateNotification })

        // Expired while service was stopped and screen is ON -> TimeUpPrompt
        val expiredOn = sm.onRestorePersistedSession(
            persisted = session,
            nowElapsedMs = 75_000L,
            nowEpochMs = 165_000L,
            isScreenOn = true,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertTrue(expiredOn.state.gateState is GateUiState.TimeUpPrompt)

        // Reboot detected (nowElapsedMs < startElapsedMs) -> finalized cleanly
        val rebooted = sm.onRestorePersistedSession(
            persisted = session,
            nowElapsedMs = 2_000L,
            nowEpochMs = 130_000L,
            isScreenOn = true,
            isCallActive = false,
            settings = AppSettings(),
            categories = categories,
        )
        assertNull(rebooted.state.activeSession)
        val rec = rebooted.sideEffects.filterIsInstance<SessionSideEffect.RecordSession>().single().record
        assertEquals(SessionOutcome.ENDED_EARLY, rec.outcome)
        assertEquals(30, rec.effectiveUsedSeconds)
    }

    @Test
    fun `resume active vs always ask vs grace period behaviors`() {
        val sm = newMachine()
        val started = sm.onCategoryAndDurationSelected(
            state = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state,
            category = reply,
            durationSeconds = 120,
            customReason = null,
            nowElapsedMs = 2_000L,
            nowEpochMs = 2_000L,
        ).state

        val offState = sm.onScreenOff(started, nowElapsedMs = 20_000L, nowEpochMs = 20_000L).state

        val resumed = sm.onPhoneUnlocked(
            offState, 50_000L, 50_000L, false,
            AppSettings(unlockBehavior = UnlockBehavior.RESUME_ACTIVE), categories,
        )
        assertEquals(GateUiState.Hidden, resumed.state.gateState)
        assertEquals(122_000L, resumed.state.activeSession?.endElapsedMs)

        val graceOk = sm.onPhoneUnlocked(
            offState, 30_000L, 30_000L, false,
            AppSettings(unlockBehavior = UnlockBehavior.GRACE_PERIOD_15S), categories,
        )
        assertEquals(GateUiState.Hidden, graceOk.state.gateState)

        val graceExpired = sm.onPhoneUnlocked(
            offState, 40_000L, 40_000L, false,
            AppSettings(unlockBehavior = UnlockBehavior.GRACE_PERIOD_15S), categories,
        )
        assertTrue(graceExpired.state.gateState is GateUiState.UnlockPrompt)
        assertTrue(graceExpired.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.ENDED_EARLY
        })

        val alwaysAsk = sm.onPhoneUnlocked(
            offState, 25_000L, 25_000L, false,
            AppSettings(unlockBehavior = UnlockBehavior.ALWAYS_ASK), categories,
        )
        assertTrue(alwaysAsk.state.gateState is GateUiState.UnlockPrompt)
    }

    @Test
    fun `timer expiry handles screen ON, screen OFF, active call, pause, and does not clobber extension friction`() {
        val sm = newMachine()
        val activeState = sm.onCategoryAndDurationSelected(
            state = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state,
            category = reply,
            durationSeconds = 60,
            customReason = null,
            nowElapsedMs = 2_000L,
            nowEpochMs = 2_000L,
        ).state

        val stale = sm.onTimerExpired(activeState, isScreenOn = true, nowElapsedMs = 30_000L, nowEpochMs = 30_000L, categories)
        assertEquals(GateUiState.Hidden, stale.state.gateState)

        val offExpired = sm.onTimerExpired(activeState, isScreenOn = false, nowElapsedMs = 62_000L, nowEpochMs = 62_000L, categories)
        assertEquals(GateUiState.Hidden, offExpired.state.gateState)
        assertNull(offExpired.state.activeSession)

        val callExpired = sm.onTimerExpired(
            activeState, isScreenOn = true, nowElapsedMs = 62_000L, nowEpochMs = 62_000L,
            categories = categories, isCallActive = true, settings = AppSettings(ignoreDuringCalls = true),
        )
        assertEquals(GateUiState.Hidden, callExpired.state.gateState)
        assertNull(callExpired.state.activeSession)

        val pausedExpired = sm.onTimerExpired(
            activeState, isScreenOn = true, nowElapsedMs = 62_000L, nowEpochMs = 62_000L,
            categories = categories, isCallActive = false, settings = AppSettings(pausedUntilEpochMs = 999_000L),
        )
        assertEquals(GateUiState.Hidden, pausedExpired.state.gateState)
        assertNull(pausedExpired.state.activeSession)

        val onExpired = sm.onTimerExpired(activeState, isScreenOn = true, nowElapsedMs = 62_000L, nowEpochMs = 62_000L, categories)
        assertTrue(onExpired.state.gateState is GateUiState.TimeUpPrompt)

        // Extend without friction updates session immediately
        val extendedNoFriction = sm.onExtendSelected(onExpired.state, extraSeconds = 120, nowElapsedMs = 63_000L, categories = categories)
        assertEquals(GateUiState.Hidden, extendedNoFriction.state.gateState)
        assertEquals(183_000L, extendedNoFriction.state.activeSession?.endElapsedMs)
    }

    @Test
    fun `extension friction cannot be clobbered by ticker and supports back and lock`() {
        val sm = newMachine()
        val afterUnlock = sm.onCategoryAndDurationSelected(
            state = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state,
            category = justBored,
            durationSeconds = 60,
            customReason = null,
            nowElapsedMs = 2_000L,
            nowEpochMs = 2_000L,
        ).state
        val activeState = sm.onFrictionCompleted(afterUnlock, 37_000L, 37_000L).state
        val timeUp = sm.onTimerExpired(activeState, isScreenOn = true, nowElapsedMs = 97_000L, nowEpochMs = 97_000L, categories).state

        val extReq = sm.onExtendSelected(timeUp, extraSeconds = 120, nowElapsedMs = 98_000L, categories = categories)
        assertTrue(extReq.state.gateState is GateUiState.FrictionPrompt)

        // Ticker firing onTimerExpired while extension friction is active must NOT reset to TimeUpPrompt
        val tickerRace = sm.onTimerExpired(extReq.state, isScreenOn = true, nowElapsedMs = 99_000L, nowEpochMs = 99_000L, categories)
        assertTrue(tickerRace.state.gateState is GateUiState.FrictionPrompt)

        // Back from extension friction returns to TimeUpPrompt
        val backToTimeUp = sm.onBackFromFriction(extReq.state, categories)
        assertTrue(backToTimeUp.state.gateState is GateUiState.TimeUpPrompt)

        // Re-enter extension friction and complete it
        val extReq2 = sm.onExtendSelected(backToTimeUp.state, extraSeconds = 120, nowElapsedMs = 100_000L, categories = categories)
        val extended = sm.onFrictionCompleted(extReq2.state, nowElapsedMs = 135_000L, nowEpochMs = 135_000L)
        assertEquals(GateUiState.Hidden, extended.state.gateState)
        assertEquals(1, extended.state.activeSession?.extensionsCount)

        // Lock during extension friction finalizes session
        val timeUp2 = sm.onTimerExpired(extended.state, isScreenOn = true, nowElapsedMs = 255_000L, nowEpochMs = 255_000L, categories).state
        val extReq3 = sm.onExtendSelected(timeUp2, extraSeconds = 60, nowElapsedMs = 256_000L, categories = categories).state
        val lockedFromExt = sm.onLockRequested(extReq3, nowEpochMs = 257_000L)
        assertTrue(lockedFromExt.sideEffects.contains(SessionSideEffect.LockScreen))
        assertTrue(lockedFromExt.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.EXTENDED_THEN_LOCKED
        })
    }

    @Test
    fun `quick_look enforces 5s initial friction and skips friction on extend`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state
        val quickFriction = sm.onCategoryAndDurationSelected(unlocked, quickLook, 120, null, 2_000L, 2_000L).state
        assertTrue(quickFriction.gateState is GateUiState.FrictionPrompt)
        assertEquals(5, (quickFriction.gateState as GateUiState.FrictionPrompt).category.friction.waitSeconds)

        val active = sm.onFrictionCompleted(quickFriction, 7_000L, 7_000L).state
        val timeUp = sm.onTimerExpired(active, isScreenOn = true, nowElapsedMs = 127_000L, nowEpochMs = 127_000L, categories).state
        val extended = sm.onExtendSelected(timeUp, extraSeconds = 120, nowElapsedMs = 128_000L, categories = categories)
        assertEquals(GateUiState.Hidden, extended.state.gateState)
        assertEquals(248_000L, extended.state.activeSession?.endElapsedMs)
    }

    @Test
    fun `back from initial friction, lock branches, screen off, test mode, pause, and call started`() {
        val sm = newMachine()
        val unlocked = sm.onPhoneUnlocked(SessionState(), 1_000L, 1_000L, false, AppSettings(), categories).state
        val friction = sm.onCategoryAndDurationSelected(unlocked, justBored, 300, null, 2_000L, 2_000L).state

        // Back returns to UnlockPrompt
        val back = sm.onBackFromFriction(friction, categories)
        assertTrue(back.state.gateState is GateUiState.UnlockPrompt)

        // Lock on initial friction records LOCKED_IMMEDIATELY
        val lockedFriction = sm.onLockRequested(friction, nowEpochMs = 3_000L)
        assertTrue(lockedFriction.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.LOCKED_IMMEDIATELY
        })

        // Screen off on UnlockPrompt hides without LockScreen; Screen off on TimeUpPrompt finalizes without LockScreen
        val screenOffUnlock = sm.onScreenOff(unlocked, 5_000L, 5_000L)
        assertEquals(GateUiState.Hidden, screenOffUnlock.state.gateState)
        assertTrue(screenOffUnlock.sideEffects.isEmpty())

        val activeState = sm.onCategoryAndDurationSelected(unlocked, reply, 60, null, 2_000L, 2_000L).state
        val timeUp = sm.onTimerExpired(activeState, true, 62_000L, 62_000L, categories).state
        val screenOffTimeUp = sm.onScreenOff(timeUp, 63_000L, 63_000L)
        assertEquals(GateUiState.Hidden, screenOffTimeUp.state.gateState)
        assertNull(screenOffTimeUp.state.activeSession)
        assertTrue(screenOffTimeUp.sideEffects.none { it == SessionSideEffect.LockScreen })
        assertTrue(screenOffTimeUp.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.COMPLETED
        })

        // Lock while active session hidden (End & Lock Now) records ENDED_EARLY using monotonic elapsed seconds
        val earlyLock = sm.onLockRequested(activeState, nowEpochMs = 1_000L, nowElapsedMs = 14_000L)
        assertNull(earlyLock.state.activeSession)
        val earlyRec = earlyLock.sideEffects.filterIsInstance<SessionSideEffect.RecordSession>().single().record
        assertEquals(SessionOutcome.ENDED_EARLY, earlyRec.outcome)
        assertEquals(12, earlyRec.effectiveUsedSeconds)

        // Test Mode never touches real activeSession or history (both non-friction and friction paths)
        val testGate = sm.onTestGateRequested(activeState, categories).state
        val testReply = sm.onCategoryAndDurationSelected(testGate, reply, 60, null, 10_000L, 10_000L)
        assertEquals(GateUiState.Hidden, testReply.state.gateState)
        assertEquals(activeState.activeSession, testReply.state.activeSession)
        assertTrue(testReply.sideEffects.isEmpty())

        val testFriction = sm.onCategoryAndDurationSelected(testGate, justBored, 60, null, 10_000L, 10_000L).state
        val testDone = sm.onFrictionCompleted(testFriction, 45_000L, 45_000L)
        assertEquals(GateUiState.Hidden, testDone.state.gateState)
        assertEquals(activeState.activeSession, testDone.state.activeSession)
        assertTrue(testDone.sideEffects.isEmpty())

        // onPaused ends activeSession cleanly; onCallStarted hides visible TimeUpPrompt cleanly
        val paused = sm.onPaused(activeState, nowEpochMs = 15_000L, nowElapsedMs = 10_000L)
        assertNull(paused.state.activeSession)
        assertTrue(paused.sideEffects.any {
            it is SessionSideEffect.RecordSession && it.record.outcome == SessionOutcome.ENDED_EARLY
        })

        val callHide = sm.onCallStarted(timeUp, nowEpochMs = 64_000L, settings = AppSettings(ignoreDuringCalls = true))
        assertEquals(GateUiState.Hidden, callHide.state.gateState)
        assertNull(callHide.state.activeSession)
    }

    @Test
    fun `ActiveSession remainingSecondsAt computes ceiling and clamps at zero`() {
        val session = ActiveSession(
            id = "s1",
            categoryId = "quick_look",
            categoryName = "Quick look",
            emoji = "⚡",
            customReason = null,
            startedAtEpochMs = 1_000L,
            startElapsedMs = 1_000L,
            endElapsedMs = 11_000L,
            plannedSeconds = 10,
        )
        assertEquals(10, session.remainingSecondsAt(1_000L))
        assertEquals(1, session.remainingSecondsAt(10_001L))
        assertEquals(0, session.remainingSecondsAt(11_000L))
        assertEquals(0, session.remainingSecondsAt(15_000L))
    }
}
