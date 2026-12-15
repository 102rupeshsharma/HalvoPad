package com.halvopad.app.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * Other apps that also turn the phone into a Bluetooth controller. They clash with Halvopad:
 *  - Android lets only one app at a time hold Bluetooth controller (HID device) mode.
 *  - A PC remembers the phone as whichever app it was paired with: a PC paired with ZORIN
 *    knows the phone as the ZORIN gamepad and ignores Halvopad's mouse until paired again.
 * Each package must also be listed under <queries> in the manifest, or Android hides it.
 */
object OtherControllerApps {
    /** Package name to the name people know it by. */
    private val KNOWN = mapOf("com.ps2gamepad" to "ZORIN")

    /** Names of the known controller apps installed on this phone. */
    fun installed(context: Context): List<String> =
        KNOWN.filterKeys { isInstalled(context, it) }.values.toList()

    private fun isInstalled(context: Context, packageName: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }
}
