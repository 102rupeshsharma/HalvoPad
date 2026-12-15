package com.halvopad.app.core

/** Where a finger first touched. See PLAN.md "Gesture rules". */
enum class Region { MOVE_LEFT, MOVE_RIGHT, LEFT_BUTTON, RIGHT_BUTTON, NONE }

/**
 * The touchpad's regions, in pixels: the click strip along the bottom (left half = left button,
 * right half = right button) and the move area above it, split down the centre.
 */
data class Layout(val width: Float, val height: Float, val stripTop: Float) {

    val centreX: Float get() = width / 2f
    val stripHeight: Float get() = height - stripTop

    fun regionAt(x: Float, y: Float): Region = when {
        x < 0f || y < 0f || x > width || y > height -> Region.NONE
        y >= stripTop -> if (x < centreX) Region.LEFT_BUTTON else Region.RIGHT_BUTTON
        else -> if (x < centreX) Region.MOVE_LEFT else Region.MOVE_RIGHT
    }

    companion object {
        /** The strip is never shorter than this, so it stays easy to hit without looking. */
        const val MIN_STRIP_DP = 96f

        /** And never taller than this share of the pad, so there is room left to move. */
        const val MAX_STRIP_SHARE = 0.5f

        fun of(width: Float, height: Float, density: Float, stripPercent: Int): Layout {
            val wanted = height * stripPercent / 100f
            val strip = maxOf(wanted, MIN_STRIP_DP * density).coerceAtMost(height * MAX_STRIP_SHARE)
            return Layout(width, height, height - strip)
        }
    }
}
