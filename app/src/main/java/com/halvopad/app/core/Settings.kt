package com.halvopad.app.core

/**
 * Everything the person can change in Settings, plus what the app remembers between runs.
 * Values are always inside their ranges: [clamped] fixes anything out of range.
 */
data class Settings(
    /** 1 (slow) to 10 (fast). */
    val pointerSpeed: Int = DEFAULT_LEVEL,
    /** 1 (slow) to 10 (fast). Level 5 is the plan's 1 wheel step per 24dp. */
    val scrollSpeed: Int = DEFAULT_LEVEL,
    val reverseScroll: Boolean = false,
    val vibration: Boolean = true,
    /** Click strip height as a share of the pad height, in percent. */
    val stripPercent: Int = DEFAULT_STRIP_PERCENT,
    /** While Halvopad is in use, the phone is called "Halvopad" on Bluetooth, so the PC lists it so. */
    val showAsHalvopad: Boolean = true,
) {
    /** Finger travel, in dp, for one wheel step. */
    val scrollStepDp: Float get() = SCROLL_DP_AT_LEVEL_1 / scrollSpeed

    fun clamped(): Settings = copy(
        pointerSpeed = pointerSpeed.coerceIn(MIN_LEVEL, MAX_LEVEL),
        scrollSpeed = scrollSpeed.coerceIn(MIN_LEVEL, MAX_LEVEL),
        stripPercent = stripPercent.coerceIn(MIN_STRIP_PERCENT, MAX_STRIP_PERCENT),
    )

    companion object {
        const val MIN_LEVEL = 1
        const val MAX_LEVEL = 10
        const val DEFAULT_LEVEL = 5
        const val MIN_STRIP_PERCENT = 15
        const val MAX_STRIP_PERCENT = 35
        const val DEFAULT_STRIP_PERCENT = 22
        private const val SCROLL_DP_AT_LEVEL_1 = 120f // level 5 -> 24dp
    }
}

/**
 * Turns [Settings] into plain key/value pairs and back, so saving and loading can be tested
 * without Android. Missing, unreadable or out-of-range values fall back to defaults.
 */
object SettingsCodec {
    const val POINTER_SPEED = "pointer_speed"
    const val SCROLL_SPEED = "scroll_speed"
    const val REVERSE_SCROLL = "reverse_scroll"
    const val VIBRATION = "vibration"
    const val STRIP_PERCENT = "strip_percent"
    const val SHOW_AS_HALVOPAD = "show_as_halvopad"

    fun encode(s: Settings): Map<String, Any> = mapOf(
        POINTER_SPEED to s.pointerSpeed,
        SCROLL_SPEED to s.scrollSpeed,
        REVERSE_SCROLL to s.reverseScroll,
        VIBRATION to s.vibration,
        STRIP_PERCENT to s.stripPercent,
        SHOW_AS_HALVOPAD to s.showAsHalvopad,
    )

    fun decode(values: Map<String, *>): Settings {
        val d = Settings()
        return Settings(
            pointerSpeed = (values[POINTER_SPEED] as? Int) ?: d.pointerSpeed,
            scrollSpeed = (values[SCROLL_SPEED] as? Int) ?: d.scrollSpeed,
            reverseScroll = (values[REVERSE_SCROLL] as? Boolean) ?: d.reverseScroll,
            vibration = (values[VIBRATION] as? Boolean) ?: d.vibration,
            stripPercent = (values[STRIP_PERCENT] as? Int) ?: d.stripPercent,
            showAsHalvopad = (values[SHOW_AS_HALVOPAD] as? Boolean) ?: d.showAsHalvopad,
        ).clamped()
    }
}
