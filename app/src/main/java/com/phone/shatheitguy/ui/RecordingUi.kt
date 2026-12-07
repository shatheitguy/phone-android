package com.phone.shatheitguy.ui

import android.Manifest
import android.content.Intent
import android.media.MediaPlayer
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.CallEntry
import com.phone.shatheitguy.telecom.Recorder
import com.phone.shatheitguy.telecom.Recording
import com.phone.shatheitguy.telecom.RecordingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** All recordings, refreshed when one is added or deleted. */
@Composable
private fun rememberRecordings(): List<Recording> {
    val ctx = LocalContext.current
    val list by produceState(emptyList<Recording>(), RecordingsStore.version) {
        value = withContext(Dispatchers.IO) { RecordingsStore.all(ctx) }
    }
    return list
}

/** On a call in a contact card or call details: a play button when that call was recorded. */
@Composable
fun RecordingBadge(call: CallEntry) {
    val c = LocalIos.current
    val store = LocalStore.current
    val list = rememberRecordings()
    val r = remember(list, call) { RecordingsStore.forCall(list, call.number, call.date, call.duration) } ?: return
    var open by remember { mutableStateOf(false) }
    // A round play button at the end of the row, like a voicemail.
    Box(Modifier.size(34.dp).clip(CircleShape).background(c.fill).tap { open = true }, contentAlignment = Alignment.Center) {
        Icon(IosIcons.Play, null, tint = systemAccent(), modifier = Modifier.size(14.dp))
    }
    if (open) RecordingPlayer(r, store.nameFor(call) ?: call.number.ifBlank { "Unknown" }) { open = false }
}

/** The recording player: a sheet with the name, a scrubber, play / pause, share and delete. */
@Composable
fun RecordingPlayer(r: Recording, title: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalIos.current
    val player = remember(r) { runCatching { MediaPlayer().apply { setDataSource(ctx, r.uri); prepare() } }.getOrNull() }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    val total = player?.duration?.coerceAtLeast(1) ?: 1
    DisposableEffect(player) {
        player?.setOnCompletionListener { playing = false; pos = 0; it.seekTo(0) }
        onDispose { runCatching { player?.release() } }
    }
    LaunchedEffect(playing) { while (playing) { pos = player?.currentPosition ?: 0; delay(200) } }
    fun mmss(ms: Int) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

    BottomSheetDialog(onDismiss) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(8.dp)
                    .clip(RoundedCornerShape(22.dp)).background(if (c.dark) Color(0xFF2C2C2E) else Color.White)
                    .tap { }.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Fmt.day(r.start)}, ${Fmt.time(r.start)}", fontSize = 14.sp, color = c.secondary)
                Spacer(Modifier.height(12.dp))
                if (player == null) {
                    Text("This recording can't be played.", fontSize = 15.sp, color = c.secondary)
                } else {
                    Slider(
                        value = pos.toFloat() / total, onValueChange = { pos = (it * total).toInt(); player.seekTo(pos) },
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = c.label, inactiveTrackColor = c.separator),
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(mmss(pos), fontSize = 12.sp, color = c.secondary)
                        Spacer(Modifier.weight(1f))
                        Text("-" + mmss(total - pos), fontSize = 12.sp, color = c.secondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Icon(IosIcons.Share, null, tint = systemAccent(), modifier = Modifier.size(26.dp).tap {
                        val send = Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, r.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    })
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(c.label).tap {
                            val p = player ?: return@tap
                            if (playing) p.pause() else p.start()
                            playing = !playing
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (playing) PhoneIcons.Pause else IosIcons.Play, null, tint = c.bg, modifier = Modifier.size(28.dp))
                    }
                    Icon(IosIcons.Trash, null, tint = c.red, modifier = Modifier.size(26.dp).tap { confirmDelete = true })
                }
            }
    }
    if (confirmDelete) {
        ConfirmDialog("Delete Recording?", "This recording will be deleted.", "Delete", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            player?.let { runCatching { it.stop() } }
            RecordingsStore.delete(ctx, r)
            onDismiss()
        }
    }
}

/** Settings ▸ Recordings: every recording, newest first. */
@Composable
fun RecordingsScreen(back: () -> Unit) {
    val c = LocalIos.current
    val store = LocalStore.current
    val list = rememberRecordings()
    var open by remember { mutableStateOf<Recording?>(null) }
    fun title(r: Recording) = store.contactFor(r.number)?.name ?: r.number.ifBlank { "Unknown" }
    SettingsPage("Recordings", back) {
        if (list.isEmpty()) item {
            Text(
                "No recordings yet. Tap Record during a call, or turn on Record Calls Automatically. Recordings are saved in the Recordings/Call folder.",
                fontSize = 15.sp, color = c.secondary, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(32.dp),
            )
        } else item {
            SettingsGroup(footer = "${list.size} recording${if (list.size == 1) "" else "s"} in the Recordings/Call folder, also in Files.") {
                list.forEachIndexed { i, r ->
                    SettingsRow(title(r), value = "${Fmt.day(r.start)} ${Fmt.time(r.start)}", last = i == list.lastIndex) { open = r }
                }
            }
        }
    }
    open?.let { r -> RecordingPlayer(r, title(r)) { open = null } }
}

/** How automatic recording is set, for the Settings row. */
fun recordingSummary(mode: Int) = when (mode) { 1 -> "All Calls"; 2 -> "Unknown Callers"; 3 -> "Contacts"; else -> "Off" }

/**
 * Settings ▸ Call Recording. Turning recording on also sets up Recording Helper (Android only lets you
 * switch an accessibility service on yourself), so there's no separate option for it.
 */
@Composable
fun CallRecordingScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val c = LocalIos.current
    val prefs = AppPrefs.get(ctx)
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1500); tick++ } }
    var mode by remember { mutableIntStateOf(Recorder.autoMode(ctx)) }
    var notice by remember { mutableStateOf<Int?>(null) }
    var showHelper by remember { mutableStateOf(false) }
    val clear = remember(tick) { Recorder.canRecordClearly(ctx) }
    val helper = remember(tick) { RecordHelperState.on(ctx) }
    val list = rememberRecordings()
    fun setUpHelper() { if (!clear && !RecordHelperState.on(ctx) && !RecordHelperState.tryEnable(ctx)) showHelper = true }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { mode = 0; prefs.putInt(Recorder.AutoPref, 0); app.toast("Phone needs the microphone to record calls.") }
        else setUpHelper()
    }
    fun choose(m: Int) {
        if (m != 0 && !prefs.flag(Recorder.NoticePref, false)) { notice = m; return }
        val wasOff = mode == 0
        mode = m; prefs.putInt(Recorder.AutoPref, m)
        if (m == 0) return
        if (!Recorder.canRecord(ctx)) mic.launch(Manifest.permission.RECORD_AUDIO)
        else if (wasOff) setUpHelper()
    }
    SettingsPage("Call Recording", back) {
        if (mode != 0 && !clear && !helper) item {
            SettingsGroup(footer = "During a call Android gives Phone only silence until Recording Helper is on.") {
                SettingsRow("Finish Setting Up Recording", titleColor = c.red, last = true) { showHelper = true }
            }
        }
        item {
            SettingsGroup(
                footer = "Tap Record on the call screen to record any call. Turn this on to record calls by themselves." +
                    if (mode != 0) "" else " In many places, including the UAE, you need the other person's consent.",
            ) {
                SettingsToggle("Record Calls Automatically", mode != 0, last = mode == 0) { on -> choose(if (on) 1 else 0) }
                if (mode != 0) {
                    listOf(1 to "All Calls", 2 to "Unknown Callers", 3 to "Contacts").forEachIndexed { i, (m, label) ->
                        SettingsRow(
                            label, chevron = false, last = i == 2,
                            trailing = { if (mode == m) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                        ) { choose(m) }
                    }
                }
            }
        }
        item {
            SettingsGroup(
                footer = if (clear) "Phone is installed as a system app, so it records both sides of the call clearly. Recordings are saved in the Recordings/Call folder, also in Files."
                else "Phone records through the microphone: you clearly, the other person best on speaker. Recordings are saved in the Recordings/Call folder, also in Files. On a rooted phone, the Phone Recorder Magisk module records both sides clearly.",
            ) {
                SettingsRow("Recordings", value = if (list.isEmpty()) null else list.size.toString()) { app.push(Route.Recordings) }
                SettingsRow("Quality", value = if (clear) "Both Sides" else "Microphone", chevron = false, last = true, onClick = null)
            }
        }
        if (!clear) item {
            SettingsGroup(footer = "Android never gives an app the other person's voice, so Phone records it through the microphone. On speaker the microphone hears them clearly; from the earpiece it can't. The call goes back to the earpiece when recording stops.") {
                SettingsToggle("Speaker While Recording", prefs.flag(Recorder.SpeakerPref, true), last = true) { prefs.setFlag(Recorder.SpeakerPref, it) }
            }
        }
    }
    if (showHelper) RecordHelperDialog { showHelper = false }
    notice?.let { m ->
        ConfirmDialog(
            "Recording Calls",
            "In many places, including the UAE, you need the other person's consent before recording a call. Tell them the call is being recorded.",
            "I Understand", destructive = false, onDismiss = { notice = null },
        ) {
            notice = null
            prefs.setFlag(Recorder.NoticePref, true)
            choose(m)
        }
    }
}

/** Whether the Recording Helper accessibility service is turned on. */
object RecordHelperState {
    fun on(ctx: android.content.Context): Boolean {
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = android.content.ComponentName(ctx, com.phone.shatheitguy.telecom.RecordHelper::class.java)
        return enabled.split(':').any { android.content.ComponentName.unflattenFromString(it) == me }
    }

    /**
     * Turns the helper on by itself when Phone has been allowed to change secure settings (granted once
     * from a computer: adb shell pm grant com.phone.shatheitguy android.permission.WRITE_SECURE_SETTINGS).
     */
    fun tryEnable(ctx: android.content.Context): Boolean {
        if (ctx.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") != android.content.pm.PackageManager.PERMISSION_GRANTED) return false
        return runCatching {
            val cr = ctx.contentResolver
            val me = android.content.ComponentName(ctx, com.phone.shatheitguy.telecom.RecordHelper::class.java).flattenToString()
            val now = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val list = now.split(':').filter { it.isNotBlank() && it != me } + me
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list.joinToString(":"))
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            on(ctx)
        }.getOrDefault(false)
    }
}

/**
 * Explains Recording Helper and opens the two places to turn it on: App info (Allow restricted
 * settings, needed for apps installed from a file on Android 13+) and Accessibility.
 */
@Composable
fun RecordHelperDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalIos.current
    BottomSheetDialog(onDismiss) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(8.dp)
                .clip(RoundedCornerShape(22.dp)).background(if (c.dark) Color(0xFF2C2C2E) else Color.White)
                .tap { }.padding(20.dp),
        ) {
            Text("Turn On Recording Helper", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label)
            Spacer(Modifier.height(8.dp))
            Text(
                "During a call Android gives other apps only silence. Recording Helper lets Phone hear the call through the microphone (best on speaker). It reads nothing on your screen.",
                fontSize = 15.sp, color = c.secondary,
            )
            Spacer(Modifier.height(12.dp))
            Text("1.  App info ▸ ⋮ ▸ Allow restricted settings", fontSize = 15.sp, color = c.label)
            Text("2.  Accessibility ▸ Phone Recording Helper ▸ On", fontSize = 15.sp, color = c.label)
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(c.fill).tap {
                    runCatching {
                        ctx.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Text("1. Open App Info", fontSize = 17.sp, color = systemAccent()) }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(systemAccent()).tap {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    onDismiss()
                },
                contentAlignment = Alignment.Center,
            ) { Text("2. Open Accessibility", fontSize = 17.sp, color = Color.White, fontWeight = FontWeight.SemiBold) }
        }
    }
}
