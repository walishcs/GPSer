package com.gpser.ui.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import kotlin.math.roundToInt
import kotlin.math.roundToLong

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

data class HyperTapVibrationSpec(
    val durationMs: Long,
    val amplitude: Int,
)

internal fun computeHyperTapVibrationSpec(
    tapNumber: Int,
    totalTaps: Int = 10,
): HyperTapVibrationSpec {
    val clampedTotal = totalTaps.coerceAtLeast(2)
    val clampedTap = tapNumber.coerceIn(1, clampedTotal)
    val progress = (clampedTap - 1).toFloat() / (clampedTotal - 1).toFloat()
    val durationMs = (14f + progress * 34f).roundToLong()
    val amplitude = (40f + progress * 215f).roundToInt().coerceIn(1, 255)
    return HyperTapVibrationSpec(durationMs = durationMs, amplitude = amplitude)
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

@Suppress("DEPRECATION")
private fun resolveVibrator(context: Context): Vibrator? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }
}

private fun isSystemHapticEnabled(context: Context): Boolean {
    return runCatching {
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1,
        ) != 0
    }.getOrDefault(true)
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

    /**
     * Escalating pulse as the user taps on the max speed stop (steps 1..9).
     */
    fun hyperUnlockTap(tapNumber: Int, totalTaps: Int = 10) {
        val context = view.context
        if (!isSystemHapticEnabled(context)) return
        val spec = computeHyperTapVibrationSpec(tapNumber = tapNumber, totalTaps = totalTaps)
        val vibrator = resolveVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val amplitude = if (vibrator.hasAmplitudeControl()) {
                spec.amplitude
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            val played = runCatching {
                vibrator.vibrate(VibrationEffect.createOneShot(spec.durationMs, amplitude))
                true
            }.getOrDefault(false)
            if (played) return
        }
        view.performGpserHaptic(GpserHapticEffect.SLIDER_STEP)
    }

    /**
     * Longer multi-stage explosive vibration burst upon unlocking the hidden hyper-speed slider.
     */
    fun hyperUnlockExplosion() {
        val context = view.context
        if (!isSystemHapticEnabled(context)) return
        val vibrator = resolveVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val played = runCatching {
                val timings = longArrayOf(0L, 32L, 22L, 46L, 20L, 280L, 40L, 95L, 35L, 55L)
                val effect = if (vibrator.hasAmplitudeControl()) {
                    val amplitudes = intArrayOf(0, 150, 0, 210, 0, 255, 0, 180, 0, 95)
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
                true
            }.getOrDefault(false)
            if (played) return
        }
        view.performGpserHaptic(GpserHapticEffect.LONG_PRESS)
    }

    /**
     * Punchier detent when scrubbing across hyper-speed tiers (200..1000 km/h).
     */
    fun hyperSliderStep(tierIndex: Int) {
        val context = view.context
        if (!isSystemHapticEnabled(context)) return
        val clamped = tierIndex.coerceIn(0, 4)
        val vibrator = resolveVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val durationMs = 16L + clamped * 5L
            val amplitude = if (vibrator.hasAmplitudeControl()) {
                (110 + clamped * 36).coerceIn(1, 255)
            } else {
                VibrationEffect.DEFAULT_AMPLITUDE
            }
            val played = runCatching {
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
                true
            }.getOrDefault(false)
            if (played) return
        }
        view.performGpserHaptic(GpserHapticEffect.SLIDER_STEP)
    }
}

@Composable
fun rememberGpserHaptics(): GpserHaptics {
    val view = LocalView.current
    return remember(view) { GpserHaptics(view) }
}
