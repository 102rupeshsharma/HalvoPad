package com.halvopad.app.ui

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** The short vibration when a click area is pressed (PLAN.md Phase 3). Never blocks the caller. */
class Haptics(context: Context) {

    var enabled = true

    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    private val worker by lazy { Handler(HandlerThread("halvopad-haptics").apply { start() }.looper) }

    fun click() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        worker.post { v.vibrate(VibrationEffect.createOneShot(CLICK_MS, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    private companion object {
        const val CLICK_MS = 20L
    }
}
