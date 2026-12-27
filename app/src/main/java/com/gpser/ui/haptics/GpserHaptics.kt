package com.gpser.ui.haptics

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Semantic haptic feedback effects mapped to Android platform [HapticFeedbackConstants],
 * following Material Design Android haptics guidelines:
 * - Always invoke via [View.performHapticFeedback] without ignore flags so user system
 *   touch-feedback preferences are respected.
 * - Match haptic weight and texture to user intent (discrete detents, binary toggles,
 *   light controls, primary confirmations, gesture boundaries, and rejections).
 */
enum class GpserHapticEffect {
    BUTTON_TAP,
    PRIMARY_CONFIRM,
    SLIDER_STEP,
    SLIDER_FREQUENT_STEP,
    TOGGLE_ON,
    TOGGLE_OFF,
    GESTURE_START,
    GESTURE_THRESHOLD,
    GESTURE_END,
    LONG_PRESS,
    REJECT,
}

internal fun resolveHapticFeedbackConstant(
    effect: GpserHapticEffect,
    apiLevel: Int = Build.VERSION.SDK_INT,
): Int {
    return when (effect) {
        GpserHapticEffect.BUTTON_TAP -> HapticFeedbackConstants.CONTEXT_CLICK

        GpserHapticEffect.PRIMARY_CONFIRM -> {
            if (apiLevel >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
        }

        GpserHapticEffect.SLIDER_STEP -> {
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }

        GpserHapticEffect.SLIDER_FREQUENT_STEP -> {
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }

        GpserHapticEffect.TOGGLE_ON -> {
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
        }

        GpserHapticEffect.TOGGLE_OFF -> {
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_OFF
            } else {
                HapticFeedbackConstants.CONTEXT_CLICK
            }
        }

        GpserHapticEffect.GESTURE_START -> {
            if (apiLevel >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_START
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
        }

        GpserHapticEffect.GESTURE_THRESHOLD -> {
            if (apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
        }

        GpserHapticEffect.GESTURE_END -> {
            if (apiLevel >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.GESTURE_END
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY_RELEASE
            }
        }

        GpserHapticEffect.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS

        GpserHapticEffect.REJECT -> {
            if (apiLevel >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        }
    }
}

fun View.performGpserHaptic(effect: GpserHapticEffect) {
    performHapticFeedback(resolveHapticFeedbackConstant(effect))
}

@Stable
class GpserHaptics(private val view: View) {
    fun buttonTap() = view.performGpserHaptic(GpserHapticEffect.BUTTON_TAP)
    fun primaryConfirm() = view.performGpserHaptic(GpserHapticEffect.PRIMARY_CONFIRM)
    fun sliderStep() = view.performGpserHaptic(GpserHapticEffect.SLIDER_STEP)
    fun sliderFrequentStep() = view.performGpserHaptic(GpserHapticEffect.SLIDER_FREQUENT_STEP)
    fun toggle(enabled: Boolean) {
        view.performGpserHaptic(
            if (enabled) GpserHapticEffect.TOGGLE_ON else GpserHapticEffect.TOGGLE_OFF,
        )
    }
    fun gestureStart() = view.performGpserHaptic(GpserHapticEffect.GESTURE_START)
    fun gestureThreshold() = view.performGpserHaptic(GpserHapticEffect.GESTURE_THRESHOLD)
    fun gestureEnd() = view.performGpserHaptic(GpserHapticEffect.GESTURE_END)
    fun longPress() = view.performGpserHaptic(GpserHapticEffect.LONG_PRESS)
    fun reject() = view.performGpserHaptic(GpserHapticEffect.REJECT)
}

@Composable
fun rememberGpserHaptics(): GpserHaptics {
    val view = LocalView.current
    return remember(view) { GpserHaptics(view) }
}
