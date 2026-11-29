package com.earalarm.app.alarm

import android.app.AlarmManager
import android.content.Context
import android.os.SystemClock
import com.earalarm.app.appContainer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimerSchedulerTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val scheduler get() = context.appContainer.scheduler
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java))

    @Test fun resumesAdjustedPausedTimeAndRejectsAnOldDelivery() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.startTimer(120_000)
        val oldDeadline = requireNotNull(scheduler.timerState().deadlineElapsedRealtime)
        val oldToken = context.getSharedPreferences("scheduled", Context.MODE_PRIVATE).getString("token/timer/0", null)
        scheduler.pauseTimer()
        val paused = scheduler.timerState()
        scheduler.adjustTimer(60_000)
        scheduler.startTimer(5_000) // A delayed second tap cannot overwrite a paused timer.
        assertFalse(scheduler.timerState().running)
        assertEquals(paused.remaining + 60_000, scheduler.timerState().remaining)
        scheduler.resumeTimer()
        val running = scheduler.timerState()
        assertTrue(running.running)
        assertEquals(180_000, running.total)
        assertNull(scheduler.consume("timer/0", oldDeadline, oldToken))
        scheduler.resetTimer()
        assertEquals(0, scheduler.timerState().remaining)
    }

    @Test fun reapplyingRestoresTimerAndSnoozeButRebootClearsBoth() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        scheduler.startTimer(60_000)
        scheduler.snooze(0L, 5)
        val deadlines = alarms.scheduledAlarms.map { it.triggerAtMs }.toSet()
        assertEquals(2, deadlines.size)
        context.getSystemService(AlarmManager::class.java).cancelAll()
        assertTrue(alarms.scheduledAlarms.isEmpty())
        scheduler.restore(reapply = true)
        assertEquals(deadlines, alarms.scheduledAlarms.map { it.triggerAtMs }.toSet())
        assertNotNull(scheduler.timerState().deadlineElapsedRealtime)
        scheduler.restore(afterBoot = true)
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertFalse(scheduler.timerState().running)
    }

    @Test fun countdownUsesTheDeadlineAndNeverGoesNegative() {
        val now = SystemClock.elapsedRealtime()
        val timer = AlarmScheduler.TimerState(60_000, 90_000, now + 60_000)
        assertEquals(58_765L, timer.remainingAt(now + 1235))
        assertEquals(0L, timer.remainingAt(now + 90_000))
        assertFalse(timer.canAdjust(10_000, -60_000))
    }
}
