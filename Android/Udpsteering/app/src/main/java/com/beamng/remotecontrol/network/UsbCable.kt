package com.beamng.remotecontrol.network

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings

/** Is the phone on a computer's USB port, and where is its USB tethering switch? */
object UsbCable {

    /** UsbManager.ACTION_USB_STATE: a sticky system broadcast, but hidden from the SDK. */
    const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"

    /** "connected" is only true with a USB host at the other end, so not on a wall charger. */
    fun isComputer(intent: Intent): Boolean = intent.getBooleanExtra("connected", false)

    /**
     * Opens the page with the USB tethering switch. No public action exists for it,
     * so the known pages are tried first and the general network settings last.
     */
    fun openTetherSettings(context: Context): Boolean {
        val pages = listOf(
            Intent("android.settings.TETHER_SETTINGS"),
            Intent().setComponent(ComponentName(SETTINGS, "$SETTINGS.Settings\$TetherSettingsActivity")),
            Intent().setComponent(ComponentName(SETTINGS, "$SETTINGS.TetherSettings")),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (page in pages) {
            try {
                context.startActivity(page)
                return true
            } catch (e: ActivityNotFoundException) {
                // not on this phone
            } catch (e: SecurityException) {
                // there, but closed to other apps
            }
        }
        return false
    }

    private const val SETTINGS = "com.android.settings"
}
