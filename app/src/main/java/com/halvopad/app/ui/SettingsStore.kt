package com.halvopad.app.ui

import android.content.Context
import com.halvopad.app.core.NameMemory
import com.halvopad.app.core.PcMemory
import com.halvopad.app.core.Settings
import com.halvopad.app.core.SettingsCodec

/** Settings and memory, saved in SharedPreferences. The rules live in [SettingsCodec]. */
class SettingsStore(context: Context) : PcMemory, NameMemory {

    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(): Settings = SettingsCodec.decode(prefs.all)

    fun save(settings: Settings) {
        val editor = prefs.edit()
        for ((key, value) in SettingsCodec.encode(settings.clamped())) {
            when (value) {
                is Int -> editor.putInt(key, value)
                is Boolean -> editor.putBoolean(key, value)
            }
        }
        editor.apply()
    }

    override var lastPcAddress: String?
        get() = prefs.getString(LAST_PC, null)
        set(value) = prefs.edit().putString(LAST_PC, value).apply()

    override var autoConnect: Boolean
        get() = prefs.getBoolean(AUTO_CONNECT, true)
        set(value) = prefs.edit().putBoolean(AUTO_CONNECT, value).apply()

    override fun rememberHalvopadPairing(address: String) {
        val all = prefs.getStringSet(HALVOPAD_PAIRINGS, emptySet()).orEmpty() + address
        prefs.edit().putStringSet(HALVOPAD_PAIRINGS, all).apply()
    }

    override fun pairedWithHalvopad(address: String): Boolean =
        address in prefs.getStringSet(HALVOPAD_PAIRINGS, emptySet()).orEmpty()

    override var originalBluetoothName: String?
        get() = prefs.getString(ORIGINAL_NAME, null)
        set(value) = prefs.edit().putString(ORIGINAL_NAME, value).apply()

    /** True once the first-run pairing help has been shown. */
    var helpShown: Boolean
        get() = prefs.getBoolean(HELP_SHOWN, false)
        set(value) = prefs.edit().putBoolean(HELP_SHOWN, value).apply()

    private companion object {
        const val FILE = "halvopad"
        const val LAST_PC = "last_pc"
        const val AUTO_CONNECT = "auto_connect"
        const val HELP_SHOWN = "help_shown"
        const val HALVOPAD_PAIRINGS = "halvopad_pairings"
        const val ORIGINAL_NAME = "original_bluetooth_name"
    }
}
