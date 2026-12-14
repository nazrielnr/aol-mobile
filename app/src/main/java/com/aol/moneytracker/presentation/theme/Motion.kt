package com.aol.moneytracker.presentation.theme

import androidx.compose.animation.core.spring
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * The app's motion, in one place.
 *
 * Most movement is a spring, so it can start from wherever a finger left it and carry its speed on.
 * Movement that is timed against a clock instead (the opening) is built from the pieces below, and
 * each piece hands on its speed to the next: nothing ever stops dead and starts again, which is what
 * reads as a stutter.
 */
object Motion {
    /** Sheets, cards and panels that move as a whole: settles quickly, overshoots a hair. */
    val Sheet = spring<Float>(dampingRatio = 0.86f, stiffness = 260f, visibilityThreshold = 0.0005f)

    /** Small things answering a touch. */
    val Snappy = spring<Float>(dampingRatio = 0.8f, stiffness = 500f, visibilityThreshold = 0.001f)

    /** Where [t] is between [from] and [to], as 0..1. */
    fun phase(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

    fun lerp(from: Float, to: Float, x: Float): Float = from + (to - from) * x

    /** Starts at rest, ends at rest, fastest in the middle. */
    fun easeInOut(x: Float): Float = (0.5f - 0.5f * cos(PI.toFloat() * x.coerceIn(0f, 1f)))

    /** Starts fast, ends at rest. */
    fun easeOut(x: Float): Float = 1f - (1f - x.coerceIn(0f, 1f)).let { it * it * it }

    /**
     * Where a spring is [millis] after it was let go at [from] with [velocity] (units a second),
     * heading for [to]. The same spring [spring] would run, worked out for any moment at once, so a
     * clock can drive it.
     */
    fun springAt(
        millis: Float,
        from: Float,
        to: Float,
        dampingRatio: Float,
        stiffness: Float,
        velocity: Float = 0f
    ): Float {
        if (millis <= 0f) return from
        val t = millis / 1000f
        val w = sqrt(stiffness)
        val z = dampingRatio
        val x0 = from - to
        return to + when {
            z < 1f -> {
                val wd = w * sqrt(1f - z * z)
                exp(-z * w * t) * (x0 * cos(wd * t) + (velocity + z * w * x0) / wd * kotlin.math.sin(wd * t))
            }

            z == 1f -> (x0 + (velocity + w * x0) * t) * exp(-w * t)

            else -> {
                val root = w * sqrt(z * z - 1f)
                val r1 = -z * w + root
                val r2 = -z * w - root
                val c2 = (velocity - r1 * x0) / (r2 - r1)
                val c1 = x0 - c2
                c1 * exp(r1 * t) + c2 * exp(r2 * t)
            }
        }
    }

    /**
     * Growth that compounds: [rate] is how much faster it grows each millisecond (as a natural log).
     * Rather than leaping straight to that pace, it gathers it over [rampMillis], so it can follow
     * something that came to rest.
     */
    fun compound(millis: Float, rate: Float, rampMillis: Float): Float {
        val u = millis.coerceAtLeast(0f)
        val gathered = if (u < rampMillis) u * u / (2f * rampMillis) else u - rampMillis / 2f
        return exp(rate * gathered)
    }

    /** How long [compound] takes to grow [factor] times. */
    fun compoundMillis(factor: Float, rate: Float, rampMillis: Float): Float {
        val needed = kotlin.math.ln(factor) / rate
        return if (needed < rampMillis / 2f) sqrt(2f * rampMillis * needed) else needed + rampMillis / 2f
    }
}
