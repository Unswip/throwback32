// Throwback32 file, GPL-3.0-or-later; see LICENSE.
package dev.armbat

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.view.Display

/** Keeps the native side told how the phone's panel is turned (sensor_rotation.h). */
internal object GuestSensors {
    private var listener: DisplayManager.DisplayListener? = null

    fun start(host: Activity) {
        val manager = host.getSystemService(DisplayManager::class.java)
        fun update() {
            manager.getDisplay(Display.DEFAULT_DISPLAY)?.let { GuestNatives.setSensorRotation(it.rotation) }
        }
        listener?.let(manager::unregisterDisplayListener)
        listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) update()
            }
        }.also { manager.registerDisplayListener(it, Handler(Looper.getMainLooper())) }
        update()
    }
}
