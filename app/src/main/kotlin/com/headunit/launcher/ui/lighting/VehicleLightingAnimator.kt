package com.headunit.launcher.ui.lighting

import kotlin.math.PI
import kotlin.math.cos

/**
 * The light effects as pure functions of elapsed seconds from a monotonic
 * clock: no timers, no tasks, and the frame rate cannot change the result -
 * 30 fps and 120 fps breathe and blink exactly alike. Customisable through
 * the profile's [BreathingEffect], per set.
 */
object VehicleLightingAnimator {

    /** Breathing: min to max over the cycle, smooth at both ends. */
    fun breathing(elapsedSeconds: Double, effect: BreathingEffect): Float {
        val duration = effect.durationSeconds.coerceAtLeast(0.1)
        val wave = 0.5 - 0.5 * cos(elapsedSeconds * 2.0 * PI / duration)
        return (effect.minLevel + (effect.maxLevel - effect.minLevel) * wave).toFloat()
    }

    /** Indicators: 90 blinks a minute, half lit, soft edges. */
    fun blink(elapsedSeconds: Double): Float {
        val phase = (elapsedSeconds * 1.5) % 1.0
        return when {
            phase < 0.42 -> 1.0f
            phase < 0.5 -> ((0.5 - phase) / 0.08).toFloat()
            phase < 0.92 -> 0.0f
            else -> ((phase - 0.92) / 0.08).toFloat()
        }
    }
}
