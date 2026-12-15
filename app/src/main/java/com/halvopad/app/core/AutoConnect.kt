package com.halvopad.app.core

/**
 * When to try registering the mouse again after Android refused it. Usually another controller
 * app (ZORIN) still held the slot: Android takes it away from an app about 0.3 s after that app
 * leaves the screen, so a retry a moment later succeeds. Gives up after a few tries; "Try again"
 * then starts over.
 */
object RegisterRetry {
    const val MAX_TRIES = 4

    /** Wait before retry number [tries] + 1 (1, 2, 4, 8 s), or null to give up. */
    fun delayMs(tries: Int): Long? =
        if (tries < 0 || tries >= MAX_TRIES) null else 1_000L shl tries
}

/**
 * When to connect to the last PC by itself (PLAN.md Phase 5).
 *
 * Tries as soon as the mouse is ready while Halvopad is on screen, then waits longer after
 * each failed try (PC asleep or out of range), up to [MAX_DELAY_MS]. An explicit Disconnect
 * turns it off until the person connects again.
 */
object AutoConnect {
    /** First try: a short pause lets Android reconnect a remembered PC by itself first. */
    const val FIRST_DELAY_MS = 300L
    const val MAX_DELAY_MS = 30_000L

    fun shouldTry(state: LinkState, onScreen: Boolean, enabled: Boolean, lastPcAddress: String?): Boolean =
        onScreen && enabled && !lastPcAddress.isNullOrEmpty() && state.phase == LinkPhase.READY

    /** Wait before try number [failures] + 1: 0.3 s, then 2, 4, 8, 16, 30, 30... s. */
    fun delayMs(failures: Int): Long {
        if (failures <= 0) return FIRST_DELAY_MS
        val doubling = 2_000L shl (failures - 1).coerceAtMost(10)
        return doubling.coerceAtMost(MAX_DELAY_MS)
    }
}
