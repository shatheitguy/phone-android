package com.phone.shatheitguy.ui

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.MainActivity
import com.phone.shatheitguy.data.Recents
import com.phone.shatheitguy.telecom.Calls
import com.phone.shatheitguy.telecom.Reminders
import com.phone.shatheitguy.telecom.number
import com.phone.shatheitguy.telecom.Dialer
import com.phone.shatheitguy.telecom.can
import com.phone.shatheitguy.telecom.displayName
import com.phone.shatheitguy.telecom.isConference
import com.phone.shatheitguy.telecom.stateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val White = Color.White
private val Dim = Color.White.copy(alpha = 0.6f)
private val ButtonBg = Color.White.copy(alpha = 0.16f)

/** The full call screen: incoming, choosing a line, calling, and on a call. */
@Composable
fun InCallScreen(onFinish: () -> Unit) {
    val ctx = LocalContext.current
    Calls.version
    val top = Calls.top
    val primary = Calls.primary
    var lastName by remember { mutableStateOf("") }
    var lastPhoto by remember { mutableStateOf<String?>(null) }
    var lastContact by remember { mutableStateOf<Long?>(null) }
    if (primary != null) {
        val n = primary.displayName(ctx)
        val who = Calls.caller(primary)
        val p = who?.photo
        val id = who?.contactId
        SideEffect { lastName = n; lastPhoto = p; lastContact = id }
    }
    // The caller's Contact Poster, if they have one: it fills the screen behind the call.
    val poster by produceState(lastContact?.let { com.phone.shatheitguy.data.Posters.cached(it) }, lastContact) {
        val id = lastContact
        value = if (id == null) null else withContext(Dispatchers.IO) { com.phone.shatheitguy.data.Posters.load(ctx, id) }
    }
    LaunchedEffect(top.isEmpty()) {
        if (top.isEmpty()) { delay(1100); onFinish() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val pb = poster
        if (pb != null) PosterBackdrop(pb) else Backdrop(lastPhoto)
      CompositionLocalProvider(LocalPosterShowing provides (pb != null)) {
        val mode = when {
            primary == null -> "ended"
            primary.stateOf() == Call.STATE_RINGING -> "ringing"
            primary.stateOf() == Call.STATE_SELECT_PHONE_ACCOUNT -> "line"
            else -> "call"
        }
        AnimatedContent(mode, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "callMode") { m ->
            when (m) {
                "ringing" -> primary?.let { IncomingCall(it, waiting = top.size > 1) }
                "line" -> primary?.let { ChooseLine(it) }
                "call" -> OngoingCall()
                else -> Ended(lastName)
            }
        }
      }
    }
}

/** True while a Contact Poster fills the call screen: the round photo would only repeat it. */
private val LocalPosterShowing = staticCompositionLocalOf { false }

@Composable
private fun PosterBackdrop(bmp: android.graphics.Bitmap) {
    Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    // Darker at the top (name) and bottom (buttons) so white text stays easy to read.
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.6f), 0.3f to Color.Black.copy(alpha = 0.1f),
                0.55f to Color.Black.copy(alpha = 0.15f), 1f to Color.Black.copy(alpha = 0.8f),
            ),
        ),
    )
}

@Composable
private fun Backdrop(photo: String?) {
    val bmp = rememberPhoto(photo)
    if (bmp != null && Build.VERSION.SDK_INT >= 31) {
        Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize().blur(60.dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF3A3F4B), Color(0xFF1B1D22), Color(0xFF0B0B0D)))))
    }
}

@Composable
private fun Header(name: String, status: String, photo: String?, showAvatar: Boolean = true, onInfo: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (showAvatar && !LocalPosterShowing.current) {
            Avatar(name.takeIf { it.any(Char::isLetter) }, photo, 92.dp)
            Spacer(Modifier.height(14.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                name, color = White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Normal, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
            )
            if (onInfo != null) {
                Spacer(Modifier.width(8.dp))
                Icon(IosIcons.Info, null, tint = White, modifier = Modifier.size(26.dp).tap(onClick = onInfo))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(status, color = Dim, fontSize = 18.sp)
    }
}

@Composable
private fun Ended(name: String) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 70.dp)) {
        Header(name.ifBlank { "Call" }, "call ended", null, showAvatar = false)
    }
}

// ---------- Incoming ----------

private val QuickReplies = listOf("Sorry, I can't talk right now.", "I'm on my way.", "Can I call you later?")

@Composable
private fun IncomingCall(call: Call, waiting: Boolean) {
    val ctx = LocalContext.current
    val caller = Calls.caller(call)
    var replies by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(false) }
    val line = remember(call) { Dialer.lineLabel(ctx, call.details.accountHandle?.id) }
    val slideWanted = remember { AppPrefs.get(ctx).flag(SlideToAnswerPref, true) }
    var locked by remember { mutableStateOf(isLocked(ctx)) }
    // Follow the lock state while ringing: unlocking with a fingerprint swaps in the buttons.
    LaunchedEffect(Unit) { while (true) { delay(400); locked = isLocked(ctx) } }
    val slide = slideWanted && locked && !waiting
    var remind by remember { mutableStateOf(false) }
    PowerButtonDecline(call)
    if (slide) {
        LockedIncoming(call, line, onMessage = { replies = true }, onRemind = { remind = true })
    } else Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 60.dp, bottom = 40.dp)) {
        Header(
            call.displayName(ctx),
            listOfNotNull(caller?.label, if (waiting) "call waiting" else "incoming call", line).joinToString(" · "),
            caller?.photo,
        )
        Spacer(Modifier.weight(1f))
        if (call.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                SmallAction(PhoneIcons.Message, "Message") { replies = true }
            }
            Spacer(Modifier.height(36.dp))
        }
        if (waiting) {
            val canHold = Calls.active?.can(Call.Details.CAPABILITY_HOLD) == true
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundAction(PhoneIcons.HangUp, "End & Accept", CallRed, White) { Calls.endAndAnswer() }
                if (canHold) RoundAction(PhoneIcons.Pause, "Hold & Accept", CallGreen, White) { Calls.holdAndAnswer() }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                RoundAction(PhoneIcons.Close, "Decline", ButtonBg, White) { Calls.end(call) }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundAction(PhoneIcons.HangUp, "Decline", CallRed, White) { Calls.end(call) }
                RoundAction(PhoneIcons.Handset, "Accept", CallGreen, White) { Calls.answer(call) }
            }
        }
    }
    if (replies) {
        ActionSheet(
            null,
            QuickReplies.map { r -> MenuAction(r, null) { call.reject(true, r) } } + MenuAction("Custom…", null) { custom = true },
        ) { replies = false }
    }
    if (custom) InputDialog("Reply", "", "Send", onDismiss = { custom = false }) { call.reject(true, it); custom = false }
    if (remind) {
        val name = call.displayName(ctx)
        val num = number(call)
        ActionSheet(
            "Remind Me",
            listOf(
                MenuAction("In 15 Minutes", null) { Reminders.schedule(ctx, name, num, 15 * 60_000L); Calls.end(call) },
                MenuAction("In 1 Hour", null) { Reminders.schedule(ctx, name, num, 60 * 60_000L); Calls.end(call) },
                MenuAction("In 3 Hours", null) { Reminders.schedule(ctx, name, num, 3 * 60 * 60_000L); Calls.end(call) },
            ),
        ) { remind = false }
    }
}

/**
 * The iPhone lock-screen call: caller ID small and grey (with the S mark when they're not a
 * contact), the number big, Message and Remind Me, and the slider. Both buttons decline the call.
 */
@Composable
private fun LockedIncoming(call: Call, line: String?, onMessage: () -> Unit, onRemind: () -> Unit) {
    val ctx = LocalContext.current
    val caller = Calls.caller(call)
    val known = caller?.name != null
    val num = number(call)
    val big = if (known) caller!!.name!! else call.displayName(ctx)
    val cnap = call.details.callerDisplayName?.takeIf { it.isNotBlank() && !known }
    val small = when {
        known -> listOfNotNull(caller?.label, line).joinToString(" · ").ifBlank { null }
        cnap != null && num.isNotBlank() -> cnap
        else -> line
    }
    val bigText = if (cnap != null && num.isNotBlank()) Dialer.format(ctx, num) else big
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 70.dp, bottom = 44.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (small != null) Row(verticalAlignment = Alignment.CenterVertically) {
                if (!known) {
                    Box(Modifier.size(15.dp).clip(RoundedCornerShape(3.dp)).background(White), contentAlignment = Alignment.Center) {
                        Text("S", fontSize = 10.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    small.uppercase(), color = White.copy(alpha = 0.6f), fontSize = 17.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                bigText, color = White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 34.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (call.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT)) GlassAction(PhoneIcons.Message, "Message", onMessage) else Spacer(Modifier.width(1.dp))
            if (num.isNotBlank()) GlassAction(IosIcons.Clock, "Remind Me", onRemind)
        }
        Spacer(Modifier.height(40.dp))
        SlideToAnswer(Modifier.padding(horizontal = 30.dp)) { Calls.answer(call) }
    }
}

@Composable
private fun GlassAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.tap(onClick = onClick)) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(White.copy(alpha = 0.2f)).border(0.6.dp, White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = White, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = White, fontSize = 15.sp)
    }
}

/**
 * The power button, like the iPhone side button: one press silences the ring (Android does that),
 * a second press within a few seconds declines. The screen stays on while ringing, so the screen
 * going off means the button was pressed.
 */
@Composable
private fun PowerButtonDecline(call: Call) {
    val ctx = LocalContext.current
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(call) {
        view.keepScreenOn = true
        var offAt = 0L
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) {
                if (call.stateOf() != Call.STATE_RINGING) return
                when (i.action) {
                    android.content.Intent.ACTION_SCREEN_OFF -> {
                        offAt = android.os.SystemClock.elapsedRealtime()
                        runCatching { ctx.getSystemService(android.telecom.TelecomManager::class.java)?.silenceRinger() }
                    }
                    android.content.Intent.ACTION_SCREEN_ON ->
                        if (offAt > 0 && android.os.SystemClock.elapsedRealtime() - offAt < 4000) Calls.end(call)
                }
            }
        }
        val f = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_SCREEN_OFF); addAction(android.content.Intent.ACTION_SCREEN_ON)
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, rx, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { view.keepScreenOn = false; runCatching { ctx.unregisterReceiver(rx) } }
    }
}

// ---------- Choose a SIM ----------

@Composable
private fun ChooseLine(call: Call) {
    val ctx = LocalContext.current
    val handles: List<PhoneAccountHandle> = remember(call) {
        @Suppress("DEPRECATION")
        fun from(b: android.os.Bundle?) = runCatching { b?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS) }.getOrNull()
        (from(call.details.extras) ?: from(call.details.intentExtras))?.takeIf { it.isNotEmpty() } ?: Dialer.lines(ctx).map { it.handle }
    }
    val lines = remember(handles) { val all = Dialer.lines(ctx); handles.map { h -> h to (all.firstOrNull { it.handle == h }?.label ?: "SIM") } }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(top = 60.dp, bottom = 40.dp)) {
        Header(call.displayName(ctx), "choose a line", Calls.caller(call)?.photo)
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ButtonBg)) {
            lines.forEachIndexed { i, (h, label) ->
                if (i > 0) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.15f)))
                Row(
                    Modifier.fillMaxWidth().height(56.dp).tap { call.phoneAccountSelected(h, false) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(PhoneIcons.Sim, null, tint = White, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(label, color = White, fontSize = 18.sp)
                }
            }
        }
        Spacer(Modifier.height(30.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            RoundAction(PhoneIcons.HangUp, "Cancel", CallRed, White) { call.disconnect() }
        }
    }
}

// ---------- On a call ----------

@Composable
private fun OngoingCall() {
    val ctx = LocalContext.current
    Calls.version
    val call = Calls.primary ?: return
    val others = Calls.top.filter { it != call }
    val audio = Calls.audio
    val state = call.stateOf()
    var keypad by remember { mutableStateOf(false) }
    var dtmf by remember { mutableStateOf("") }
    var audioMenu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var participants by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    val status = when (state) {
        Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_NEW -> "calling…"
        Call.STATE_HOLDING -> "on hold"
        Call.STATE_DISCONNECTING -> "ending…"
        Call.STATE_ACTIVE -> call.details.connectTimeMillis.takeIf { it > 0 }?.let { Recents.timer((now - it).coerceAtLeast(0) / 1000) } ?: ""
        else -> ""
    }
    val caller = Calls.caller(call)

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(bottom = 36.dp)) {
        // Another call on hold: tap to swap.
        others.forEach { o ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(ButtonBg)
                    .tap { swap(call, o) }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(o.displayName(ctx), color = White, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (o.stateOf() == Call.STATE_HOLDING) "on hold" else "", color = Dim, fontSize = 14.sp)
            }
        }
        RecordButton(call)
        Spacer(Modifier.height(if (others.isEmpty()) 10.dp else 4.dp))
        Header(
            if (keypad && dtmf.isNotEmpty()) dtmf else call.displayName(ctx),
            if (keypad && dtmf.isNotEmpty()) call.displayName(ctx) else listOfNotNull(caller?.label?.takeIf { state != Call.STATE_ACTIVE }, status.ifBlank { null }).joinToString(" "),
            caller?.photo,
            showAvatar = !keypad,
            onInfo = if (call.isConference()) ({ participants = true }) else null,
        )
        Spacer(Modifier.weight(1f))
        val bt = audio != null && audio.supportedRouteMask and CallAudioState.ROUTE_BLUETOOTH != 0
        val speakerOn = audio?.route == CallAudioState.ROUTE_SPEAKER
        val muted = audio?.isMuted == true
        val holding = state == Call.STATE_HOLDING
        val canHold = call.can(Call.Details.CAPABILITY_HOLD) || call.can(Call.Details.CAPABILITY_SUPPORT_HOLD)
        val canMerge = call.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.isNotEmpty()
        val two = others.isNotEmpty()
        val end: @Composable () -> Unit = { CallButton(PhoneIcons.HangUp, "end", false, bg = CallRed) { call.disconnect() } }
        if (keypad) {
            DialPad(dark = true, onPress = { ch -> dtmf += ch; call.playDtmfTone(ch) }, onRelease = { call.stopDtmfTone() })
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 30.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                Spacer(Modifier.width(84.dp))
                end()
                Box(Modifier.width(84.dp).height(76.dp), contentAlignment = Alignment.Center) {
                    Text("Hide", color = White, fontSize = 18.sp, modifier = Modifier.tap { keypad = false }.padding(12.dp))
                }
            }
        } else {
            // The iOS 27 arrangement: audio, hold and mute on top; more, end and keypad below.
            val grid: List<List<@Composable () -> Unit>> = listOf(
                listOf(
                    {
                        if (bt) CallButton(routeIcon(audio?.route), "audio", audio?.route != CallAudioState.ROUTE_EARPIECE && audio?.route != CallAudioState.ROUTE_WIRED_HEADSET) { audioMenu = true }
                        else CallButton(PhoneIcons.Speaker, "speaker", speakerOn) {
                            Calls.service?.route(if (speakerOn) CallAudioState.ROUTE_WIRED_OR_EARPIECE else CallAudioState.ROUTE_SPEAKER)
                        }
                    },
                    {
                        if (two) CallButton(PhoneIcons.Swap, "swap", false) { swap(call, others.first()) }
                        else CallButton(PhoneIcons.Pause, "hold", holding, enabled = canHold) { if (holding) call.unhold() else call.hold() }
                    },
                    { CallButton(PhoneIcons.MicOff, "mute", muted) { Calls.service?.mute(!muted) } },
                ),
                listOf(
                    { CallButton(IosIcons.More, "more", false) { more = true } },
                    end,
                    { CallButton(PhoneIcons.Keypad, "keypad", false) { keypad = true } },
                ),
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = 30.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                grid.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { row.forEach { it() } }
                }
            }
        }
        if (more) {
            ActionSheet(null, buildList {
                if (two && canMerge) add(MenuAction("Merge Calls", PhoneIcons.Merge) { merge(call) })
                if (others.size < 2) add(MenuAction("Add Call", PhoneIcons.Plus) { openApp(ctx, PhoneTab.Keypad) })
                if (two && canHold) add(MenuAction(if (holding) "Resume" else "Hold", PhoneIcons.Pause) { if (holding) call.unhold() else call.hold() })
                add(MenuAction("Contacts", PhoneIcons.Contacts) { openApp(ctx, PhoneTab.Contacts) })
            }) { more = false }
        }
    }

    if (audioMenu && audio != null) {
        val opts = ArrayList<MenuAction>()
        val mask = audio.supportedRouteMask
        if (mask and CallAudioState.ROUTE_EARPIECE != 0) opts += MenuAction("Phone", PhoneIcons.Handset, checked = audio.route == CallAudioState.ROUTE_EARPIECE) { Calls.service?.route(CallAudioState.ROUTE_EARPIECE) }
        if (mask and CallAudioState.ROUTE_WIRED_HEADSET != 0) opts += MenuAction("Headphones", PhoneIcons.Speaker, checked = audio.route == CallAudioState.ROUTE_WIRED_HEADSET) { Calls.service?.route(CallAudioState.ROUTE_WIRED_HEADSET) }
        opts += MenuAction("Speaker", PhoneIcons.Speaker, checked = audio.route == CallAudioState.ROUTE_SPEAKER) { Calls.service?.route(CallAudioState.ROUTE_SPEAKER) }
        val devices = audio.supportedBluetoothDevices
        if (devices.isEmpty()) {
            opts += MenuAction("Bluetooth", PhoneIcons.Bluetooth, checked = audio.route == CallAudioState.ROUTE_BLUETOOTH) { Calls.service?.route(CallAudioState.ROUTE_BLUETOOTH) }
        } else devices.forEach { d ->
            val name = runCatching { @Suppress("MissingPermission") d.name }.getOrNull() ?: "Bluetooth"
            opts += MenuAction(name, PhoneIcons.Bluetooth, checked = audio.route == CallAudioState.ROUTE_BLUETOOTH && audio.activeBluetoothDevice == d) {
                Calls.service?.bluetooth(d)
            }
        }
        ActionSheet(null, opts) { audioMenu = false }
    }
    if (participants && call.isConference()) {
        val opts = call.children.flatMap { child ->
            buildList {
                add(MenuAction("End ${child.displayName(ctx)}", PhoneIcons.HangUp, destructive = true) { child.disconnect() })
                if (child.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE)) add(MenuAction("Talk Privately with ${child.displayName(ctx)}", PhoneIcons.Person) { child.splitFromConference() })
            }
        }
        ActionSheet("Conference", opts) { participants = false }
    }
}

/**
 * Record, top left like iPhone: tap to start, and while recording a red dot with the time; tap again
 * to stop. Recordings show on the call in Recents and in Settings ▸ Recordings.
 */
@Composable
private fun RecordButton(call: Call) {
    val ctx = LocalContext.current
    val on = com.phone.shatheitguy.telecom.Recorder.call === call
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(on) {
        while (on) {
            elapsed = (android.os.SystemClock.elapsedRealtime() - com.phone.shatheitguy.telecom.Recorder.startedAt) / 1000
            delay(500)
        }
    }
    fun go() {
        com.phone.shatheitguy.telecom.Recorder.toggle(ctx, call)
        if (!on && com.phone.shatheitguy.telecom.Recorder.call !== call)
            android.widget.Toast.makeText(ctx, "Couldn't start recording.", android.widget.Toast.LENGTH_SHORT).show()
    }
    val mic = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { ok ->
        if (ok) go() else android.widget.Toast.makeText(ctx, "Phone needs the microphone to record calls.", android.widget.Toast.LENGTH_SHORT).show()
    }
    var needHelper by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp)) {
        Row(
            Modifier.clip(CircleShape).background(if (on) Color.White else ButtonBg).tap {
                // During a call Android gives other apps only silence, unless they have an accessibility
                // service on (or are a system app): without Recording Helper the recording would be empty.
                if (!on && !com.phone.shatheitguy.telecom.Recorder.canRecordClearly(ctx) && !RecordHelperState.on(ctx)) needHelper = true
                else if (on || com.phone.shatheitguy.telecom.Recorder.canRecord(ctx)) go()
                else mic.launch(android.Manifest.permission.RECORD_AUDIO)
            }.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(if (on) 10.dp else 12.dp).clip(if (on) RoundedCornerShape(2.dp) else CircleShape).background(CallRed))
            Spacer(Modifier.width(8.dp))
            Text(
                if (on) "%d:%02d".format(elapsed / 60, elapsed % 60) else "Record",
                color = if (on) Color.Black else White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            )
        }
    }
    if (needHelper) RecordHelperDialog { needHelper = false }
}

private fun routeIcon(route: Int?): ImageVector = when (route) {
    CallAudioState.ROUTE_BLUETOOTH -> PhoneIcons.Bluetooth
    else -> PhoneIcons.Speaker
}

private fun merge(call: Call) {
    if (call.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) call.mergeConference()
    else call.conferenceableCalls.firstOrNull()?.let { call.conference(it) }
}

private fun swap(current: Call, other: Call) {
    if (current.isConference() && current.can(Call.Details.CAPABILITY_SWAP_CONFERENCE)) { current.swapConference(); return }
    // Taking the other call off hold puts this one on hold.
    if (other.stateOf() == Call.STATE_HOLDING) other.unhold() else if (current.stateOf() == Call.STATE_ACTIVE) current.hold()
}

/** Opens the app on Keypad (to add a call) or Contacts, unlocking the phone first if needed. */
private fun openApp(ctx: Context, tab: PhoneTab) {
    val act = ctx.findActivity()
    val go = { ctx.startActivity(Intent(ctx, MainActivity::class.java).putExtra(MainActivity.ExtraTab, tab.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    val km = ctx.getSystemService(KeyguardManager::class.java)
    if (act != null && km?.isKeyguardLocked == true) {
        km.requestDismissKeyguard(act, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { go() }
        })
    } else go()
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

@Composable
private fun CallButton(icon: ImageVector, label: String, on: Boolean, enabled: Boolean = true, bg: Color? = null, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp)) {
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(bg ?: if (on) White else ButtonBg)
                .border(0.5.dp, if (bg == null && !on) Color.White.copy(alpha = 0.22f) else Color.Transparent, CircleShape)
                .tap(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            val tint = if (on) Color.Black else White
            Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = if (enabled) White else Dim, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, label: String?, bg: Color, fg: Color, size: Dp = 76.dp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(bg).tap(onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.45f))
        }
        if (label != null) {
            Spacer(Modifier.height(8.dp))
            Text(label, color = White, fontSize = 15.sp)
        }
    }
}

@Composable
private fun SmallAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.tap(onClick = onClick)) {
        Icon(icon, null, tint = White, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = White, fontSize = 14.sp)
    }
}

/** Press-and-hold aware tap: [onPress] when touched, [onRelease] when let go. */
fun Modifier.pressRelease(onPress: () -> Unit, onRelease: () -> Unit, onLong: (() -> Unit)? = null): Modifier = composed {
    // The latest callbacks, so a key always sends its tone to the call that's in front now.
    val press by rememberUpdatedState(onPress)
    val release by rememberUpdatedState(onRelease)
    val long by rememberUpdatedState(onLong)
    pointerInput(onLong != null) {
        detectTapGestures(
            onPress = {
                press()
                tryAwaitRelease()
                release()
            },
            onLongPress = if (onLong != null) ({ _ -> long?.invoke() }) else null,
        )
    }
}

// ---------- Slide to answer ----------

/** Settings flag: slide to answer when the phone is locked (buttons otherwise). */
const val SlideToAnswerPref = "slideToAnswer"

private fun isLocked(ctx: Context) =
    ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

/**
 * The iPhone lock-screen answer control: drag the green handset to the end of the track.
 * Let go early and it springs back. TalkBack users get a plain "Answer" action.
 */
@Composable
private fun SlideToAnswer(modifier: Modifier = Modifier, onAnswer: () -> Unit) {
    val ctx = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val answer by rememberUpdatedState(onAnswer)
    val knob = 68.dp
    val pad = 4.dp
    var trackPx by remember { mutableIntStateOf(0) }
    val maxPx = (trackPx - with(density) { (knob + pad * 2).toPx() }).coerceAtLeast(1f)
    val offset = remember { androidx.compose.animation.core.Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val shimmer = androidx.compose.animation.core.rememberInfiniteTransition(label = "shimmer")
    val glow by shimmer.animateFloat(
        -0.2f, 1.2f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(2200, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "glow",
    )
    Box(
        modifier.fillMaxWidth().height(knob + pad * 2).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.2f), Color.White.copy(alpha = 0.12f))))
            .border(0.8.dp, Color.White.copy(alpha = 0.28f), CircleShape)
            .onSizeChanged { trackPx = it.width }
            .semantics(mergeDescendants = true) {
                contentDescription = "Slide to answer"
                onClick("Answer") { if (!done) { done = true; answer() }; true }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // The light sweeping across the words, like iOS.
        val fade = (1f - offset.value / maxPx * 1.6f).coerceIn(0f, 1f)
        val sweep = glow
        Text(
            "slide to answer",
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.linearGradient(
                    0f to White.copy(alpha = 0.45f * fade),
                    (sweep - 0.12f).coerceIn(0f, 1f) to White.copy(alpha = 0.45f * fade),
                    sweep to White.copy(alpha = 0.95f * fade),
                    (sweep + 0.12f).coerceIn(0f, 1f) to White.copy(alpha = 0.45f * fade),
                    1f to White.copy(alpha = 0.45f * fade),
                ),
                fontSize = 22.sp, textAlign = TextAlign.Center,
            ),
            modifier = Modifier.fillMaxWidth().padding(start = knob),
        )
        Box(
            Modifier.padding(start = pad)
                .offset { androidx.compose.ui.unit.IntOffset(offset.value.toInt(), 0) }
                .size(knob).clip(CircleShape).background(White)
                .pointerInput(maxPx) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                if (offset.value >= maxPx * 0.85f && !done) {
                                    done = true
                                    Haptics.press(ctx)
                                    offset.animateTo(maxPx)
                                    answer()
                                } else {
                                    offset.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f))
                                }
                            }
                        },
                        onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    ) { change, dx ->
                        if (done) return@detectHorizontalDragGestures
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + dx).coerceIn(0f, maxPx)) }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(PhoneIcons.Handset, null, tint = CallGreen, modifier = Modifier.size(30.dp))
        }
    }
}
