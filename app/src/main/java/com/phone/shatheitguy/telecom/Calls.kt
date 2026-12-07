package com.phone.shatheitguy.telecom

import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phone.shatheitguy.data.ContactsRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Who's on the other end of a call, looked up in contacts. */
data class Caller(val name: String?, val photo: String?, val label: String?, val contactId: Long?)

/** All calls Telecom has given us, observable from Compose. */
object Calls {
    val all = mutableStateListOf<Call>()
    var audio by mutableStateOf<CallAudioState?>(null)
    /** Bumped on every call change, so screens read the calls' latest state. */
    var version by mutableIntStateOf(0)
        private set
    var service: CallService? = null
    /** The ringing call took over the screen, so its notification mustn't pop up as well. */
    var ringingFullScreen = false
    /** The call screen is in front right now, so the call notification stays out of the way. */
    var screenShowing = false
    private val callers = HashMap<String, Caller>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    var onChange: (() -> Unit)? = null

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = changed()
        override fun onDetailsChanged(call: Call, details: Call.Details) = changed()
        override fun onChildrenChanged(call: Call, children: MutableList<Call>) = changed()
        override fun onParentChanged(call: Call, parent: Call?) = changed()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) = changed()
        override fun onCallDestroyed(call: Call) = changed()
    }

    fun changed() {
        version++
        onChange?.invoke()
    }

    fun add(ctx: Context, call: Call) {
        call.registerCallback(callback)
        all += call
        lookup(ctx, call)
        changed()
    }

    fun remove(call: Call) {
        call.unregisterCallback(callback)
        all.remove(call)
        changed()
    }

    /** Calls shown on screen: conference participants are shown inside their conference. */
    val top: List<Call> get() { version; return all.filter { it.parent == null && it.stateOf() != Call.STATE_DISCONNECTED } }

    val ringing: Call? get() = top.firstOrNull { it.stateOf() == Call.STATE_RINGING }

    /** The call in front: ringing, then dialing, then active, then one on hold. */
    val primary: Call? get() {
        val t = top
        return t.firstOrNull { it.stateOf() == Call.STATE_RINGING }
            ?: t.firstOrNull { it.stateOf() in setOf(Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_PULLING_CALL, Call.STATE_SELECT_PHONE_ACCOUNT, Call.STATE_NEW) }
            ?: t.firstOrNull { it.stateOf() == Call.STATE_ACTIVE }
            ?: t.firstOrNull()
    }

    val active: Call? get() = top.firstOrNull { it.stateOf() == Call.STATE_ACTIVE }

    fun inCall(): Boolean = top.isNotEmpty()

    fun answer(call: Call? = ringing) { call?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    /** Declines a ringing call, or hangs up any other. */
    fun end(call: Call?) {
        call ?: return
        if (call.stateOf() == Call.STATE_RINGING) call.reject(false, null) else call.disconnect()
    }

    fun holdAndAnswer() {
        val r = ringing ?: return
        // Telecom holds the active call itself when you answer another one.
        r.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun endAndAnswer() {
        val r = ringing ?: return
        top.filter { it != r }.forEach { it.disconnect() }
        r.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun caller(call: Call): Caller? { version; return callers[number(call)] }

    private fun lookup(ctx: Context, call: Call) {
        val n = number(call)
        if (n.isBlank() || callers.containsKey(n)) return
        scope.launch {
            val f = withContext(Dispatchers.IO) { ContactsRepo.lookup(ctx, n) }
            callers[n] = Caller(f?.name, f?.photo, f?.label, f?.id)
            changed()
        }
    }

    fun clearCache() = callers.clear()
}

@Suppress("DEPRECATION")
fun Call.stateOf(): Int = if (Build.VERSION.SDK_INT >= 31) details.state else state

fun number(call: Call): String = call.details?.handle?.schemeSpecificPart.orEmpty()

fun Call.isConference() = details.hasProperty(Call.Details.PROPERTY_CONFERENCE)

fun Call.can(cap: Int) = details.can(cap)

/** The name to show: the contact, what the network says, or the number. */
fun Call.displayName(ctx: Context): String {
    if (isConference()) return "Conference"
    Calls.caller(this)?.name?.let { return it }
    if (Build.VERSION.SDK_INT >= 30) details.contactDisplayName?.takeIf { it.isNotBlank() }?.let { return it }
    details.callerDisplayName?.takeIf { it.isNotBlank() }?.let { return it }
    val n = number(this)
    if (n.isBlank()) return if (details.handlePresentation == android.telecom.TelecomManager.PRESENTATION_PAYPHONE) "Pay Phone" else "No Caller ID"
    return Dialer.format(ctx, n)
}
