package com.halvopad.app.core

/**
 * The name the PC sees. A PC lists a Bluetooth device under the phone's own Bluetooth name, so
 * while Halvopad is in use the phone is called [NAME], and its own name comes back afterwards.
 * The original name is remembered (saved), so it comes back even after the app was stopped.
 */
object BluetoothNaming {
    const val NAME = "Halvopad"

    /** What to do: set the name, and remember or forget the phone's own name. */
    data class Change(
        val setTo: String? = null,
        val rememberOriginal: String? = null,
        val forgetOriginal: Boolean = false,
    )

    /** Halvopad is on screen and the setting is on. */
    fun whileInUse(current: String?): Change = when (current) {
        null, NAME -> Change()
        else -> Change(setTo = NAME, rememberOriginal = current)
    }

    /** Halvopad left the screen, closed, or the setting was turned off. */
    fun whenAway(current: String?, original: String?): Change = when {
        original == null -> Change()
        current == NAME -> Change(setTo = original, forgetOriginal = true)
        // The person renamed the phone in the meantime: keep their new name.
        else -> Change(forgetOriginal = true)
    }
}
