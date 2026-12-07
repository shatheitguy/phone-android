package com.phone.shatheitguy.telecom

import android.app.KeyguardManager
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.phone.shatheitguy.CallActivity
import com.phone.shatheitguy.ui.AppPrefs
import com.phone.shatheitguy.ui.CallIsland

/**
 * Telecom binds this while there are calls, because we're the default Phone app.
 * It keeps [Calls] up to date, shows the call screen and the call notification,
 * and turns the screen off when the phone is held to your ear.
 */
class CallService : InCallService() {
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        Calls.service = this
        Calls.onChange = { refresh() }
        CallNotifier.channels(this)
        // Unlocking (or locking) changes whether the island can show the call.
        val f = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_SCREEN_OFF)
        }
        androidx.core.content.ContextCompat.registerReceiver(this, screenRx, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private val screenRx = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: Intent) { if (Calls.inCall()) refresh() }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Calls.add(this, call)
        val ringing = call.stateOf() == Call.STATE_RINGING
        if (!ringing || showFullScreen()) {
            runCatching { startActivity(CallActivity.intent(this)) }
        }
        refresh()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Calls.remove(call)
        refresh()
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        Calls.audio = audioState
        refresh()
    }

    override fun onDestroy() {
        Calls.onChange = null
        runCatching { unregisterReceiver(screenRx) }
        CallIsland.update(this)
        if (Calls.service === this) Calls.service = null
        releaseProximity()
        CallNotifier.cancel(this)
        Calls.clearCache()
        super.onDestroy()
    }

    /** Incoming calls take over the screen unless you chose banners and you're using the phone. */
    private fun showFullScreen(): Boolean {
        if (AppPrefs.get(this).int(PrefIncomingStyle, 0) == 0) return true
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val on = getSystemService(PowerManager::class.java)?.isInteractive == true
        return locked || !on
    }

    private fun refresh() {
        CallIsland.update(this)
        CallNotifier.update(this)
        updateProximity()
    }

    private fun updateProximity() {
        val st = Calls.primary?.stateOf()
        val route = Calls.audio?.route ?: CallAudioState.ROUTE_EARPIECE
        val want = st in setOf(Call.STATE_ACTIVE, Call.STATE_DIALING, Call.STATE_CONNECTING) && route == CallAudioState.ROUTE_EARPIECE
        if (want) {
            if (proximity?.isHeld == true) return
            val pm = getSystemService(PowerManager::class.java) ?: return
            if (!pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) return
            proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "phone:proximity").apply {
                setReferenceCounted(false)
                acquire(4 * 60 * 60 * 1000L)
            }
        } else releaseProximity()
    }

    private fun releaseProximity() {
        proximity?.let { if (it.isHeld) runCatching { it.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY) } }
        proximity = null
    }

    // ---------- Audio, used by the call screen ----------

    fun mute(on: Boolean) = setMuted(on)

    fun route(route: Int) = setAudioRoute(route)

    fun bluetooth(device: BluetoothDevice) = requestBluetoothAudio(device)

    companion object {
        const val PrefIncomingStyle = "incomingStyle"
    }
}

fun startCallScreen(ctx: android.content.Context) {
    runCatching { ctx.startActivity(CallActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
