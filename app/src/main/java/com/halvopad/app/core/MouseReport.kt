package com.halvopad.app.core

/** Button bits in byte 0 of a report. */
object Buttons {
    const val NONE = 0
    const val LEFT = 1
    const val RIGHT = 2
    const val MIDDLE = 4 // in the descriptor, not used by the app
    const val ALL = LEFT or RIGHT or MIDDLE
}

/**
 * One mouse report, as in PLAN.md "Report format": buttons, then X, Y and wheel, each
 * relative and between -127 and 127. Positive wheel = scroll up.
 */
data class MouseReport(
    val buttons: Int = Buttons.NONE,
    val dx: Int = 0,
    val dy: Int = 0,
    val wheel: Int = 0,
) {
    init {
        require(buttons in 0..Buttons.ALL) { "buttons must be 0..${Buttons.ALL}, was $buttons" }
        require(dx in -LIMIT..LIMIT) { "dx must be -$LIMIT..$LIMIT, was $dx" }
        require(dy in -LIMIT..LIMIT) { "dy must be -$LIMIT..$LIMIT, was $dy" }
        require(wheel in -LIMIT..LIMIT) { "wheel must be -$LIMIT..$LIMIT, was $wheel" }
    }

    /** The 4 data bytes for sendReport. The report ID is passed separately. */
    fun encode(): ByteArray =
        byteArrayOf(buttons.toByte(), dx.toByte(), dy.toByte(), wheel.toByte())

    companion object {
        const val LIMIT = 127

        /**
         * Turns any movement into as few reports as possible, each within the limits.
         * The pieces add up exactly to the totals, they are spread evenly so the pointer
         * travels in a straight line, and every piece carries [buttons] (so drag keeps working).
         * Always returns at least one report.
         */
        fun split(buttons: Int, dx: Int, dy: Int, wheel: Int = 0): List<MouseReport> {
            val pieces = maxOf(piecesFor(dx), piecesFor(dy), piecesFor(wheel), 1)
            return (1..pieces).map { k ->
                MouseReport(
                    buttons = buttons,
                    dx = share(dx, k, pieces),
                    dy = share(dy, k, pieces),
                    wheel = share(wheel, k, pieces),
                )
            }
        }

        private fun piecesFor(total: Int): Int {
            val size = kotlin.math.abs(total.toLong())
            return ((size + LIMIT - 1) / LIMIT).toInt()
        }

        /** Piece k of n: the difference between consecutive running totals. */
        private fun share(total: Int, k: Int, n: Int): Int {
            val upTo = total.toLong() * k / n
            val before = total.toLong() * (k - 1) / n
            return (upTo - before).toInt()
        }
    }
}

/** Where reports go. The real one sends over Bluetooth; tests use a fake that records. */
fun interface MouseSink {
    /** Queue one report for the PC. Must not block the caller. */
    fun send(report: MouseReport)
}
