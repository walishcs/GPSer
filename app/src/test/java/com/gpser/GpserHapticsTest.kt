package com.gpser

import android.os.Build
import android.view.HapticFeedbackConstants
import com.gpser.ui.haptics.GpserHapticEffect
import com.gpser.ui.haptics.computeHyperTapVibrationSpec
import com.gpser.ui.haptics.resolveHapticFeedbackConstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GpserHapticsTest {

    @Test
    fun api34Plus_usesRichMaterialHapticConstants() {
        val api = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, resolveHapticFeedbackConstant(GpserHapticEffect.BUTTON_TAP, api))
        assertEquals(HapticFeedbackConstants.CONFIRM, resolveHapticFeedbackConstant(GpserHapticEffect.PRIMARY_CONFIRM, api))
        assertEquals(HapticFeedbackConstants.SEGMENT_TICK, resolveHapticFeedbackConstant(GpserHapticEffect.SLIDER_STEP, api))
        assertEquals(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK, resolveHapticFeedbackConstant(GpserHapticEffect.SLIDER_FREQUENT_STEP, api))
        assertEquals(HapticFeedbackConstants.TOGGLE_ON, resolveHapticFeedbackConstant(GpserHapticEffect.TOGGLE_ON, api))
        assertEquals(HapticFeedbackConstants.TOGGLE_OFF, resolveHapticFeedbackConstant(GpserHapticEffect.TOGGLE_OFF, api))
        assertEquals(HapticFeedbackConstants.GESTURE_START, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_START, api))
        assertEquals(HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_THRESHOLD, api))
        assertEquals(HapticFeedbackConstants.GESTURE_END, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_END, api))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, resolveHapticFeedbackConstant(GpserHapticEffect.LONG_PRESS, api))
        assertEquals(HapticFeedbackConstants.REJECT, resolveHapticFeedbackConstant(GpserHapticEffect.REJECT, api))
    }

    @Test
    fun api30To33_fallsBackToClockTickAndContextClickForApi34Constants() {
        val api = Build.VERSION_CODES.R
        assertEquals(HapticFeedbackConstants.CONFIRM, resolveHapticFeedbackConstant(GpserHapticEffect.PRIMARY_CONFIRM, api))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, resolveHapticFeedbackConstant(GpserHapticEffect.SLIDER_STEP, api))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, resolveHapticFeedbackConstant(GpserHapticEffect.SLIDER_FREQUENT_STEP, api))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, resolveHapticFeedbackConstant(GpserHapticEffect.TOGGLE_ON, api))
        assertEquals(HapticFeedbackConstants.CONTEXT_CLICK, resolveHapticFeedbackConstant(GpserHapticEffect.TOGGLE_OFF, api))
        assertEquals(HapticFeedbackConstants.GESTURE_START, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_START, api))
        assertEquals(HapticFeedbackConstants.GESTURE_END, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_END, api))
    }

    @Test
    fun api29_usesSafeLegacyFallbacks() {
        val api = Build.VERSION_CODES.Q
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, resolveHapticFeedbackConstant(GpserHapticEffect.PRIMARY_CONFIRM, api))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, resolveHapticFeedbackConstant(GpserHapticEffect.SLIDER_STEP, api))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_START, api))
        assertEquals(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE, resolveHapticFeedbackConstant(GpserHapticEffect.GESTURE_END, api))
        assertEquals(HapticFeedbackConstants.LONG_PRESS, resolveHapticFeedbackConstant(GpserHapticEffect.REJECT, api))
    }

    @Test
    fun hyperTapVibration_escalatesMonotonicallyAcrossTenTaps() {
        val specs = (1..10).map { computeHyperTapVibrationSpec(tapNumber = it, totalTaps = 10) }
        for (index in 1 until specs.size) {
            assertTrue(specs[index].durationMs >= specs[index - 1].durationMs)
            assertTrue(specs[index].amplitude > specs[index - 1].amplitude)
        }
        assertEquals(255, specs.last().amplitude)
    }
}
