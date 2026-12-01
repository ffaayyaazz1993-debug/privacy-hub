package com.privacyhub.app

import com.privacyhub.app.data.db.FocusSessionEntity
import com.privacyhub.app.data.export.BackupManager
import com.privacyhub.app.domain.model.SessionStatus
import com.privacyhub.app.domain.model.TimerConfig
import com.privacyhub.app.domain.model.TimerType
import com.privacyhub.app.domain.pomodoro.TimerMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiTimerTest {
    private fun session(
        planned: Int = 0,
        accumulated: Long = 0,
        resumeAt: Long? = null,
        type: TimerType = TimerType.STOPWATCH,
    ) = FocusSessionEntity(
        projectId = 1, nodeId = 2, startTimestamp = 1000L,
        plannedDurationSeconds = planned, accumulatedSeconds = accumulated,
        resumeTimestamp = resumeAt, status = if (resumeAt != null) SessionStatus.RUNNING else SessionStatus.PAUSED,
        timerType = type,
    )

    @Test fun stopwatchCountsUpAndHasNoRemainingTarget() {
        val s = session(planned = 0, accumulated = 62, resumeAt = 1000L)
        assertEquals(92L, TimerMath.elapsedSeconds(s, 31_000L))
        assertEquals(0L, TimerMath.remainingSeconds(s, 31_000L))
        assertEquals("00:01:32", TimerMath.displayHms(92))
        assertEquals("02:15:08", TimerMath.displayHms(8108))
    }

    @Test fun countdownUsesPlannedMinusElapsedActiveSeconds() {
        val s = session(planned = 1500, accumulated = 300, resumeAt = 1000L, type = TimerType.COUNTDOWN)
        assertEquals(330L, TimerMath.elapsedSeconds(s, 31_000L))
        assertEquals(1170L, TimerMath.remainingSeconds(s, 31_000L))
    }

    @Test fun pausedTimeDoesNotAdvanceElapsed() {
        val s = session(planned = 600, accumulated = 120, resumeAt = null, type = TimerType.COUNTDOWN)
        assertEquals(120L, TimerMath.elapsedSeconds(s, 9_999_000L))
        assertEquals(480L, TimerMath.remainingSeconds(s, 9_999_000L))
    }

    @Test fun intervalStateDerivesRoundAndPhaseFromTimestamp() {
        val cfg = TimerConfig(workSeconds = 40, restSeconds = 10, rounds = 3, preparationSeconds = 5)
        val s = session(planned = 155, accumulated = 60, type = TimerType.INTERVAL)
        val at = 1000L // 60 banked seconds: prep 5 + work 40 + rest 10 + 5 into round-2 work
        val st = TimerMath.intervalState(s, at, cfg)
        assertEquals(2, st.round)
        assertEquals("WORK", st.phase)
        assertEquals(35L, st.remaining)
    }

    @Test fun legacyTimerTypeDefaultsToPomodoro() {
        assertEquals(TimerType.POMODORO, TimerType.from(null))
        assertEquals(TimerType.STOPWATCH, TimerType.from("STOPWATCH"))
    }

    @Test fun oldVersionBackupStillDeserialises() {
        val json = """{"version":6,"projects":[],"sessions":[]}"""
        val backup = BackupManager.deserialize(json)
        assertNotNull(backup)
        assertEquals(6, backup!!.version)
        assertTrue(backup.customTimers.isEmpty())
    }

    @Test fun sessionProfileIdDefaultsToZeroAndRoundTripsInBackup() {
        val unlinked = session()
        assertEquals(0L, unlinked.profileId)
        val linked = unlinked.copy(profileId = 42L, name = "Focus One")
        val json = BackupManager.serialize(BackupManager.Backup(sessions = listOf(linked)))
        val restored = BackupManager.deserialize(json)
        assertNotNull(restored)
        assertEquals(42L, restored!!.sessions.single().profileId)
        assertEquals("Focus One", restored.sessions.single().name)
    }
}
