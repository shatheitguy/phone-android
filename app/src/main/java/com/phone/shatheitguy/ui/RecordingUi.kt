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
import androidx.core.content.FileProvider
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
    Row(
        Modifier.padding(top = 4.dp).clip(CircleShape).background(c.fill).tap { open = true }.padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IosIcons.Play, null, tint = systemAccent(), modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(6.dp))
        Text("Recording", fontSize = 13.sp, color = systemAccent())
    }
    if (open) RecordingPlayer(r, store.nameFor(call) ?: call.number.ifBlank { "Unknown" }) { open = false }
}

/** The recording player: a sheet with the name, a scrubber, play / pause, share and delete. */
@Composable
fun RecordingPlayer(r: Recording, title: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalIos.current
    val player = remember(r) { runCatching { MediaPlayer().apply { setDataSource(r.file.absolutePath); prepare() } }.getOrNull() }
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

    val density = androidx.compose.ui.platform.LocalDensity.current
    val behind = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val own = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
        Box(Modifier.fillMaxSize().tap(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = maxOf(behind, own, 16.dp) + 8.dp)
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
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", r.file)
                        val send = Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, uri)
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
    }
    if (confirmDelete) {
        ConfirmDialog("Delete Recording?", "This recording will be deleted.", "Delete", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            player?.let { runCatching { it.stop() } }
            RecordingsStore.delete(r)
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
                "No recordings yet. Tap Record during a call, or turn on Record Calls Automatically.",
                fontSize = 15.sp, color = c.secondary, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(32.dp),
            )
        } else item {
            SettingsGroup(footer = "${list.size} recording${if (list.size == 1) "" else "s"}") {
                list.forEachIndexed { i, r ->
                    SettingsRow(title(r), value = "${Fmt.day(r.start)} ${Fmt.time(r.start)}", last = i == list.lastIndex) { open = r }
                }
            }
        }
    }
    open?.let { r -> RecordingPlayer(r, title(r)) { open = null } }
}

/** Settings ▸ Call Recording. */
@Composable
fun CallRecordingSettings(tick: Int) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val c = LocalIos.current
    val prefs = AppPrefs.get(ctx)
    var mode by remember { mutableIntStateOf(Recorder.autoMode(ctx)) }
    var notice by remember { mutableStateOf<Int?>(null) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { mode = 0; prefs.putInt(Recorder.AutoPref, 0); app.toast("Phone needs the microphone to record calls.") }
    }
    fun choose(m: Int) {
        if (m != 0 && !prefs.flag(Recorder.NoticePref, false)) { notice = m; return }
        mode = m; prefs.putInt(Recorder.AutoPref, m)
        if (m != 0 && !Recorder.canRecord(ctx)) mic.launch(Manifest.permission.RECORD_AUDIO)
    }
    val clear = remember(tick) { Recorder.canRecordClearly(ctx) }
    val helper = remember(tick) { RecordHelperState.on(ctx) }
    SettingsGroup(
        header = "Call Recording",
        footer = if (clear) "Phone is installed as a system app, so it records both sides of the call clearly."
        else "Phone records through the microphone: you clearly, the other person best on speaker. Turn on Recording Helper so Android doesn't mute it. For clear recordings of both sides on a rooted phone, install the Phone Recorder Magisk module from the Phone website.",
    ) {
        SettingsToggle("Record Calls Automatically", mode != 0) { on -> choose(if (on) 1 else 0) }
        if (mode != 0) {
            listOf(1 to "All Calls", 2 to "Unknown Callers", 3 to "Contacts").forEach { (m, label) ->
                SettingsRow(
                    label, chevron = false,
                    trailing = { if (mode == m) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                ) { choose(m) }
            }
        }
        SettingsRow("Recording Quality", value = if (clear) "Both Sides" else "Microphone", chevron = false, onClick = null)
        if (!clear) SettingsRow("Recording Helper", value = if (helper) "On" else "Off") {
            runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        SettingsRow("Recordings", last = true) { app.push(Route.Recordings) }
    }
    notice?.let { m ->
        ConfirmDialog(
            "Recording Calls",
            "In many places, including the UAE, you need the other person's consent before recording a call. Tell them the call is being recorded.",
            "I Understand", onDismiss = { notice = null },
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
}
