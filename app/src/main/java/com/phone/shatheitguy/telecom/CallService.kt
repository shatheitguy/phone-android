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
        registerReceiver(screenOn, android.content.IntentFilter(android.content.Intent.ACTION_SCREEN_ON))
    }

    /**
     * Like iPhone: wake the phone during a call and the call screen is there on the lock screen, even if
     * you'd gone Home before locking it.
     */
    private val screenOn = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: android.content.Context, i: android.content.Intent) {
            val live = Calls.all.any { it.stateOf() != Call.STATE_DISCONNECTED && it.stateOf() != Call.STATE_DISCONNECTING }
            val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            if (live && locked && !Calls.screenShowing) runCatching { startActivity(CallActivity.intent(this@CallService)) }
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Calls.add(this, call)
        val ringing = call.stateOf() == Call.STATE_RINGING
        // Like iPhone: while you're using the phone a call is only a banner; locked, it fills the screen.
        // Never both: when the screen takes over, the notification stays quiet.
        Calls.ringingFullScreen = ringing && showFullScreen()
        if (!ringing || Calls.ringingFullScreen) {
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
        audioState?.let { Recorder.routeChanged(this, it.route) }
        refresh()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(screenOn) }
        if (Recorder.active) Recorder.stop(this)
        Calls.onChange = null
        if (Calls.service === this) Calls.service = null
        releaseProximity()
        CallNotifier.cancel(this)
        Calls.clearCache()
        super.onDestroy()
    }

    /** Incoming calls take over the screen unless you chose banners and you're using the phone. */
    private fun showFullScreen(): Boolean {
        if (AppPrefs.get(this).int(PrefIncomingStyle, 1) == 0) return true
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val on = getSystemService(PowerManager::class.java)?.isInteractive == true
        // Unlocked but just sitting on the home screen: the full call screen too. In an app: a banner.
        return locked || !on || HomeScreen.showing(this)
    }

    private fun refresh() {
        Recorder.sync(this)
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
        /** 0 Full Screen, 1 Banner (the default, like iOS). */
        const val PrefIncomingStyle = "incomingStyleV2"
    }
}

fun startCallScreen(ctx: android.content.Context) {
    runCatching { ctx.startActivity(CallActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
