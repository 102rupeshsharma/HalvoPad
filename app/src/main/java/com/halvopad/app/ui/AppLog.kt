package com.halvopad.app.ui

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.halvopad.app.core.LogBuffer
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The in-app log. Lines also go to Logcat under the tag "Halvopad".
 * Listeners are always called on the main thread.
 */
object AppLog {
    private const val TAG = "Halvopad"

    private val buffer = LogBuffer()
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()

    fun i(message: String) {
        val line = buffer.add(System.currentTimeMillis(), message)
        Log.i(TAG, message)
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it(line) }
        } else {
            main.post { listeners.forEach { it(line) } }
        }
    }

    fun lines(): List<String> = buffer.lines()

    fun text(): String = buffer.text()

    fun addListener(listener: (String) -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }
}
