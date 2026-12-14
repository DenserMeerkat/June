package com.denser.june

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.denser.june.presentation.utils.GatedHapticFeedback
import com.denser.june.presentation.utils.JuneHaptics
import org.junit.Assert.assertEquals
import org.junit.Test

class JuneHapticsTest {

    private class RecordingHapticFeedback : HapticFeedback {
        val events = mutableListOf<HapticFeedbackType>()
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            events.add(hapticFeedbackType)
        }
    }

    @Test
    fun `gated haptic feedback respects dynamic enabled flag`() {
        val recorder = RecordingHapticFeedback()
        var enabled = true
        val gated = GatedHapticFeedback(recorder) { enabled }

        gated.performHapticFeedback(HapticFeedbackType.Confirm)
        enabled = false
        gated.performHapticFeedback(HapticFeedbackType.Confirm)
        enabled = true
        gated.performHapticFeedback(HapticFeedbackType.SegmentTick)

        assertEquals(
            listOf(HapticFeedbackType.Confirm, HapticFeedbackType.SegmentTick),
            recorder.events
        )
    }

    @Test
    fun `semantic methods emit expected haptic constants`() {
        val recorder = RecordingHapticFeedback()
        val haptics = JuneHaptics(recorder)

        haptics.segmentTick()
        haptics.toggle(true)
        haptics.toggle(false)
        haptics.confirm()
        haptics.reject()
        haptics.longPress()
        haptics.tick()
        haptics.gestureThreshold()

        assertEquals(
            listOf(
                HapticFeedbackType.SegmentTick,
                HapticFeedbackType.ToggleOn,
                HapticFeedbackType.ToggleOff,
                HapticFeedbackType.Confirm,
                HapticFeedbackType.Reject,
                HapticFeedbackType.LongPress,
                HapticFeedbackType.TextHandleMove,
                HapticFeedbackType.GestureThresholdActivate
            ),
            recorder.events
        )
    }

    @Test
    fun `throttled tick enforces minimum interval`() {
        val recorder = RecordingHapticFeedback()
        var fakeTimeMs = 100L
        val haptics = JuneHaptics(recorder) { fakeTimeMs }

        haptics.throttledTick(minIntervalMs = 50L)
        fakeTimeMs = 120L
        haptics.throttledTick(minIntervalMs = 50L)
        fakeTimeMs = 150L
        haptics.throttledTick(minIntervalMs = 50L)

        assertEquals(
            listOf(HapticFeedbackType.TextHandleMove, HapticFeedbackType.TextHandleMove),
            recorder.events
        )
    }
}
