package com.halvopad.app.core

/**
 * How far the pointer moves for a given finger movement: the speed setting times a mild
 * acceleration. Slow fingers get fine control, fast fingers cover distance.
 */
object PointerSpeed {
    /** At or below this finger speed (dp per ms) the slow factor applies. 0.05 = 50 dp/s. */
    const val SLOW_DP_PER_MS = 0.05f

    /** At or above this finger speed the fast factor applies. 1.5 = 1500 dp/s. */
    const val FAST_DP_PER_MS = 1.5f

    const val SLOW_FACTOR = 0.6f
    const val FAST_FACTOR = 2.2f

    /** Mouse counts per dp of finger travel at the given setting, before acceleration. */
    fun base(level: Int): Float = 0.3f * level.coerceIn(Settings.MIN_LEVEL, Settings.MAX_LEVEL)

    /** Acceleration factor for a finger speed, smooth between slow and fast. */
    fun acceleration(speedDpPerMs: Float): Float {
        val t = ((speedDpPerMs - SLOW_DP_PER_MS) / (FAST_DP_PER_MS - SLOW_DP_PER_MS)).coerceIn(0f, 1f)
        val smooth = t * t * (3f - 2f * t) // smoothstep
        return SLOW_FACTOR + (FAST_FACTOR - SLOW_FACTOR) * smooth
    }

    /** Mouse counts per dp of finger travel. */
    fun gain(level: Int, speedDpPerMs: Float): Float = base(level) * acceleration(speedDpPerMs)
}
