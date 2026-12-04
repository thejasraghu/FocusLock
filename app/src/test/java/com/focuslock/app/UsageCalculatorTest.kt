package com.focuslock.app

import com.focuslock.app.domain.RawEvent
import com.focuslock.app.domain.UsageCalculator
import com.focuslock.app.domain.UsageCalculator.ACTIVITY_PAUSED
import com.focuslock.app.domain.UsageCalculator.ACTIVITY_RESUMED
import com.focuslock.app.domain.UsageCalculator.DEVICE_SHUTDOWN
import com.focuslock.app.domain.UsageCalculator.KEYGUARD_SHOWN
import com.focuslock.app.domain.UsageCalculator.SCREEN_NON_INTERACTIVE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UsageCalculatorTest {

    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val yt = "com.google.android.youtube"

    private fun resume(pkg: String, t: Long, cls: String = "Main") = RawEvent(pkg, cls, ACTIVITY_RESUMED, t)
    private fun pause(pkg: String, t: Long, cls: String = "Main") = RawEvent(pkg, cls, ACTIVITY_PAUSED, t)

    @Test
    fun simpleSession() {
        val events = listOf(resume(ig, 10 * min), pause(ig, 25 * min))
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(15 * min, result[ig])
    }

    @Test
    fun multipleSessionsAddUp() {
        val events = listOf(
            resume(ig, 0), pause(ig, 5 * min),
            resume(yt, 6 * min), pause(yt, 16 * min),
            resume(ig, 20 * min), pause(ig, 30 * min),
        )
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(15 * min, result[ig])
        assertEquals(10 * min, result[yt])
    }

    @Test
    fun activityTransitionsInsideOneAppDoNotSplitTheSession() {
        // Feed -> Stories: B resumes before A's pause is logged.
        val events = listOf(
            resume(ig, 0, "Feed"),
            resume(ig, 2 * min, "Stories"),
            pause(ig, 2 * min + 10, "Feed"),
            pause(ig, 7 * min, "Stories"),
        )
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(7 * min, result[ig])
    }

    @Test
    fun missingPauseIsClosedByNextAppResume() {
        val events = listOf(resume(ig, 0), resume(yt, 4 * min), pause(yt, 6 * min))
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(4 * min, result[ig])
        assertEquals(2 * min, result[yt])
    }

    @Test
    fun screenOffStopsCounting() {
        val events = listOf(
            resume(ig, 0),
            RawEvent("android", null, SCREEN_NON_INTERACTIVE, 3 * min),
            // pause arrives after screen-off and must not add time
            pause(ig, 9 * min),
        )
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(3 * min, result[ig])
    }

    @Test
    fun keyguardAndShutdownCloseSessions() {
        val events = listOf(
            resume(ig, 0), RawEvent("android", null, KEYGUARD_SHOWN, 2 * min),
            resume(yt, 5 * min), RawEvent("android", null, DEVICE_SHUTDOWN, 8 * min),
        )
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(2 * min, result[ig])
        assertEquals(3 * min, result[yt])
    }

    @Test
    fun sessionAcrossMidnightIsClippedToTheWindow() {
        val midnight = 100 * min
        val events = listOf(resume(ig, midnight - 10 * min), pause(ig, midnight + 4 * min))
        val today = UsageCalculator.foregroundTime(events, midnight, midnight + 60 * min)
        val yesterday = UsageCalculator.foregroundTime(events, 0, midnight)
        assertEquals(4 * min, today[ig])
        assertEquals(10 * min, yesterday[ig])
    }

    @Test
    fun openSessionCountsUntilWindowEnd() {
        val events = listOf(resume(ig, 50 * min))
        val result = UsageCalculator.foregroundTime(events, 0, 53 * min)
        assertEquals(3 * min, result[ig])
    }

    @Test
    fun eventsAfterWindowAreIgnored() {
        val events = listOf(resume(ig, 10 * min), pause(ig, 20 * min), resume(ig, 70 * min), pause(ig, 80 * min))
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(10 * min, result[ig])
    }

    @Test
    fun pauseOfOtherAppIsIgnored() {
        val events = listOf(resume(ig, 0), pause(yt, 1 * min), pause(ig, 5 * min))
        val result = UsageCalculator.foregroundTime(events, 0, 60 * min)
        assertEquals(5 * min, result[ig])
        assertNull(result[yt])
    }

    @Test
    fun emptyOrInvertedWindowGivesNothing() {
        assertEquals(0, UsageCalculator.foregroundTime(listOf(resume(ig, 0)), 10, 10).size)
        assertEquals(0, UsageCalculator.foregroundTime(emptyList(), 0, 100).size)
    }
}
