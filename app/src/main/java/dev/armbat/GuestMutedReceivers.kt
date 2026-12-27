// Throwback32 file, GPL-3.0-or-later; see LICENSE.
package dev.armbat

import android.content.BroadcastReceiver
import android.content.IntentFilter
import java.util.Collections
import java.util.WeakHashMap

/**
 * Receivers a guest registers that are never handed to the platform.
 *
 * Polarbit's ad view (Raging Thunder) builds an Amazon banner when this message
 * arrives, and that SDK dies on a ClassCastException to TelephonyManager, which
 * ends the game. Without the receiver the banner is never built.
 */
internal object GuestMutedReceivers {
    private const val AD_MESSAGE = "com.polarbit.fuse.ads.custom.intent.action.message"
    private val muted = Collections.newSetFromMap(WeakHashMap<BroadcastReceiver, Boolean>())

    @Synchronized
    fun mute(receiver: BroadcastReceiver?, filter: IntentFilter?): Boolean {
        if (receiver == null || filter?.hasAction(AD_MESSAGE) != true) return false
        muted.add(receiver)
        return true
    }

    @Synchronized
    fun forget(receiver: BroadcastReceiver?): Boolean = receiver != null && muted.remove(receiver)
}
