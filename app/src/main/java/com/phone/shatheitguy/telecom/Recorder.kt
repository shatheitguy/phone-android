package com.phone.shatheitguy.telecom

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.telecom.Call
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phone.shatheitguy.ui.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Call recording, automatic or with the Record button. Recordings are saved in the phone's
 * Recordings/Call folder, so they show up in Files too.
 *
 * When Phone is installed as a system app (the Magisk module on a rooted phone) it records the call
 * itself: both sides, clear. Otherwise it records the microphone. Android silences some microphone
 * modes during a call, so Phone listens for a moment and moves to the next mode if it only gets silence.
 */
object Recorder {
    /** Settings: 0 off, 1 all calls, 2 unknown callers, 3 contacts. */
    const val AutoPref = "recordAuto"
    /** Settings: you read the consent notice. */
    const val NoticePref = "recordNoticeSeen"
    /**
     * Settings: switch the call to speaker while recording through the microphone. Android never gives
     * an app the other person's voice, so from the earpiece the microphone barely hears them.
     */
    const val SpeakerPref = "recordOnSpeaker"

    /** The call being recorded, or null. */
    var call by mutableStateOf<Call?>(null)
        private set
    /** When recording started, for the timer ([SystemClock.elapsedRealtime]). */
    var startedAt by mutableLongStateOf(0L)
        private set
    /** Recording the call itself (both sides) rather than the microphone. */
    var clear by mutableStateOf(false)
        private set

    private var rec: MediaRecorder? = null
    private var temp: File? = null
    /** Finished pieces of this recording: a new piece starts whenever the call changes speaker/earpiece. */
    private val parts = ArrayList<File>()
    private var srcList: List<Int> = emptyList()
    private var srcIndex = 0
    private var lastRoute = -1
    private var restart: Job? = null
    private var name: String = ""
    private var stamp: Long = 0L
    private var probe: Job? = null
    /** We put the call on speaker for the recording, so we put it back afterwards. */
    private var speakerByUs = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** Calls automatic recording already looked at (so stopping by hand isn't undone). */
    private val handled = HashSet<Call>()

    val active get() = call != null

    fun canRecord(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Phone is a system app with the call-audio permission: clear, two-sided recordings. */
    fun canRecordClearly(ctx: Context) =
        ctx.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT") == PackageManager.PERMISSION_GRANTED

    fun autoMode(ctx: Context) = AppPrefs.get(ctx).int(AutoPref, 0)

    /** Called on every call change: starts automatic recording, and stops when the call ends. */
    fun sync(ctx: Context) {
        val c = call
        if (c != null && (c !in Calls.all || c.stateOf() == Call.STATE_DISCONNECTED || c.stateOf() == Call.STATE_DISCONNECTING)) stop(ctx)
        handled.retainAll(Calls.all.toSet())
        if (active) return
        val mode = autoMode(ctx)
        if (mode == 0 || !canRecord(ctx)) return
        val p = Calls.primary ?: return
        if (p.stateOf() != Call.STATE_ACTIVE || p in handled) return
        val known = Calls.caller(p)?.contactId != null
        // Wait for the contact lookup before deciding "unknown" vs "contacts".
        if (mode != 1 && Calls.caller(p) == null && number(p).isNotBlank()) return
        handled += p
        val want = when (mode) { 1 -> true; 2 -> !known; 3 -> known; else -> false }
        if (!want) return
        // Without Recording Helper (or the system-app module) Android hands Phone only silence in a call.
        if (!canRecordClearly(ctx) && !com.phone.shatheitguy.ui.RecordHelperState.on(ctx)) {
            Toast.makeText(ctx, "Call not recorded: turn on Recording Helper in Phone ▸ Settings ▸ Call Recording.", Toast.LENGTH_LONG).show()
            return
        }
        start(ctx, p)
    }

    fun toggle(ctx: Context, c: Call) { if (call === c) stop(ctx) else start(ctx, c) }

    private fun sources(ctx: Context) = buildList {
        if (canRecordClearly(ctx)) add(MediaRecorder.AudioSource.VOICE_CALL)
        add(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        add(MediaRecorder.AudioSource.MIC)
        add(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
        add(MediaRecorder.AudioSource.CAMCORDER)
    }

    fun start(ctx: Context, c: Call): Boolean {
        if (active) stop(ctx)
        if (!canRecord(ctx)) return false
        handled += c
        stamp = System.currentTimeMillis()
        val who = Calls.caller(c)?.name ?: number(c).ifBlank { "Unknown" }
        name = fileName(who, stamp, number(c))
        val f = File(ctx.cacheDir, "recording/$name").apply { parentFile?.mkdirs(); delete() }
        call = c
        // Let the call service add the microphone to its foreground work before the mic opens.
        Calls.service?.let { CallNotifier.update(it) }
        parts.clear()
        val list = sources(ctx)
        srcList = list
        val first = openFrom(ctx, list, 0, f)
        if (first < 0) {
            f.delete()
            call = null
            Calls.service?.let { CallNotifier.update(it) }
            Calls.changed()
            return false
        }
        temp = f
        startedAt = SystemClock.elapsedRealtime()
        if (!clear && AppPrefs.get(ctx).flag(SpeakerPref, true) &&
            (Calls.audio?.route ?: android.telecom.CallAudioState.ROUTE_EARPIECE) == android.telecom.CallAudioState.ROUTE_EARPIECE
        ) {
            Calls.service?.route(android.telecom.CallAudioState.ROUTE_SPEAKER)
            speakerByUs = true
        }
        lastRoute = Calls.audio?.route ?: -1
        Calls.changed()
        listen(ctx, list, first, f)
        return true
    }

    /** Opens the first source from [from] on that works; its index, or -1. */
    private fun openFrom(ctx: Context, list: List<Int>, from: Int, f: File): Int {
        for (i in from until list.size) {
            val r = runCatching { open(ctx, list[i], f) }.getOrNull() ?: continue
            rec = r
            srcIndex = i
            clear = list[i] == MediaRecorder.AudioSource.VOICE_CALL
            return i
        }
        return -1
    }

    /**
     * Android gives a silenced microphone pure digital silence. If that's all we hear for a couple of
     * seconds, start over with the next microphone mode.
     */
    private fun listen(ctx: Context, list: List<Int>, index: Int, f: File) {
        probe?.cancel()
        probe = scope.launch {
            delay(400)
            runCatching { rec?.maxAmplitude }
            var heard = false
            repeat(10) {
                delay(250)
                if ((runCatching { rec?.maxAmplitude }.getOrNull() ?: 0) > 0) heard = true
            }
            if (heard || !active) return@launch
            if (index + 1 < list.size) {
                runCatching { rec?.stop() }
                runCatching { rec?.release() }
                rec = null
                f.delete()
                val next = openFrom(ctx, list, index + 1, f)
                if (next >= 0) { listen(ctx, list, next, f); return@launch }
                // Nothing else opens: go back to the first mode so at least your side may be heard.
                openFrom(ctx, list, 0, f)
            }
            Toast.makeText(
                ctx,
                "Android is muting the microphone during calls. Turn on Recording Helper in Phone ▸ Settings ▸ Call Recording.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun open(ctx: Context, src: Int, f: File): MediaRecorder {
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(src)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(if (src == MediaRecorder.AudioSource.VOICE_CALL) 16000 else 44100)
            r.setAudioEncodingBitRate(if (src == MediaRecorder.AudioSource.VOICE_CALL) 64000 else 96000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            return r
        } catch (e: Exception) {
            runCatching { r.release() }
            throw e
        }
    }

    /**
     * The call moved between speaker, earpiece, headphones or Bluetooth. Many phones lose the call's sound
     * in the new place while another app holds the microphone, so the microphone is let go for a moment
     * and the recording carries on in a new piece; the pieces are joined when the call ends.
     */
    fun routeChanged(ctx: Context, route: Int) {
        if (route == lastRoute) return
        val was = lastRoute
        lastRoute = route
        if (!active || was == -1) return
        // You moved the call yourself: it stays where you put it afterwards.
        if (route != android.telecom.CallAudioState.ROUTE_SPEAKER) speakerByUs = false
        if (clear) return
        probe?.cancel(); probe = null
        val f = temp ?: return
        val r = rec
        rec = null
        if (r != null && runCatching { r.stop() }.isSuccess && f.length() > 0) parts += f else f.delete()
        runCatching { r?.release() }
        temp = null
        restart?.cancel()
        restart = scope.launch {
            delay(700)
            if (!active) return@launch
            val next = File(f.parentFile, "part${parts.size}-${f.name}").apply { delete() }
            if (openFrom(ctx, srcList, srcIndex, next) >= 0) temp = next
        }
    }

    fun stop(ctx: Context) {
        restart?.cancel(); restart = null
        probe?.cancel(); probe = null
        val r = rec
        rec = null
        val f = temp
        temp = null
        val ok = r != null && runCatching { r.stop() }.isSuccess
        runCatching { r?.release() }
        if (speakerByUs) {
            speakerByUs = false
            if (Calls.audio?.route == android.telecom.CallAudioState.ROUTE_SPEAKER)
                Calls.service?.route(android.telecom.CallAudioState.ROUTE_WIRED_OR_EARPIECE)
        }
        call = null
        lastRoute = -1
        Calls.service?.let { CallNotifier.update(it) }
        Calls.changed()
        val pieces = ArrayList(parts)
        parts.clear()
        if (f != null) { if (ok && f.length() > 0) pieces += f else f.delete() }
        if (pieces.isEmpty()) return
        val n = name
        val app = ctx.applicationContext
        scope.launch {
            withContext(Dispatchers.IO) {
                val whole = if (pieces.size == 1) pieces[0] else File(pieces[0].parentFile, "joined-$n").also { out ->
                    out.delete()
                    if (!join(pieces, out)) pieces.maxByOrNull { it.length() }!!.copyTo(out, overwrite = true)
                }
                if (whole.length() >= 1024) RecordingsStore.publish(app, whole, n)
                whole.delete()
                pieces.forEach { it.delete() }
            }
            RecordingsStore.added()
        }
    }

    /** Joins the pieces of one recording (same format) into one file, one after another. */
    private fun join(pieces: List<File>, out: File): Boolean = runCatching {
        val muxer = android.media.MediaMuxer(out.path, android.media.MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var track = -1
        var offset = 0L
        val buf = java.nio.ByteBuffer.allocate(512 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        try {
            for (p in pieces) {
                val ex = android.media.MediaExtractor()
                try {
                    if (runCatching { ex.setDataSource(p.path) }.isFailure || ex.trackCount == 0) continue
                    ex.selectTrack(0)
                    if (track < 0) { track = muxer.addTrack(ex.getTrackFormat(0)); muxer.start() }
                    var last = 0L
                    while (true) {
                        val size = ex.readSampleData(buf, 0)
                        if (size < 0) break
                        last = ex.sampleTime
                        info.set(0, size, offset + last, if (ex.sampleFlags and android.media.MediaExtractor.SAMPLE_FLAG_SYNC != 0) android.media.MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        muxer.writeSampleData(track, buf, info)
                        ex.advance()
                    }
                    offset += last + 25_000
                } finally { ex.release() }
            }
        } finally {
            if (track >= 0) runCatching { muxer.stop() }
            muxer.release()
        }
        track >= 0
    }.getOrDefault(false)

    private fun number(c: Call) = c.details.handle?.schemeSpecificPart.orEmpty()

    /** "Ancil 2026-12-07 18.17.42 +971567232006.m4a": readable in Files, and matched back to the call. */
    fun fileName(who: String, at: Long, number: String): String {
        val safe = who.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(60).ifEmpty { "Call" }
        val time = SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date(at))
        val digits = number.filter { it.isDigit() || it == '+' }.ifEmpty { "unknown" }
        return "$safe $time $digits.m4a"
    }
}

/** A saved recording: when it started and with which number. */
data class Recording(val uri: Uri, val start: Long, val number: String, val name: String)

/** The recordings in Recordings/Call, matched to calls by number and time. */
object RecordingsStore {
    var version by mutableLongStateOf(0L)
        private set

    fun added() { version++ }

    /** Recordings/Call (Android 12+); Music/Call Recordings before that, the only place audio could go. */
    private val folder: String
        get() = if (Build.VERSION.SDK_INT >= 31) "${Environment.DIRECTORY_RECORDINGS}/Call/" else "${Environment.DIRECTORY_MUSIC}/Call Recordings/"

    private val collection: Uri
        get() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Copies a finished recording into the shared folder. */
    fun publish(ctx: Context, f: File, name: String): Uri? = runCatching {
        val cr = ctx.contentResolver
        val v = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
            if (Build.VERSION.SDK_INT >= 31) put(MediaStore.Audio.Media.IS_RECORDING, 1)
        }
        val uri = cr.insert(collection, v) ?: return@runCatching null
        cr.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
        cr.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        uri
    }.getOrNull()

    fun all(ctx: Context): List<Recording> {
        migrate(ctx)
        val out = ArrayList<Recording>()
        runCatching {
            ctx.contentResolver.query(
                collection,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATE_ADDED),
                "${MediaStore.Audio.Media.RELATIVE_PATH} = ?", arrayOf(folder), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val n = c.getString(1) ?: continue
                    val (start, num) = parse(n) ?: (c.getLong(2) * 1000 to "")
                    out += Recording(ContentUris.withAppendedId(collection, id), start, num, n)
                }
            }
        }
        return out.sortedByDescending { it.start }
    }

    private val pattern = Regex("""(\d{4}-\d{2}-\d{2} \d{2}\.\d{2}\.\d{2}) (\S+)\.m4a$""")

    private fun parse(n: String): Pair<Long, String>? {
        val m = pattern.find(n) ?: return null
        val t = runCatching { SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).parse(m.groupValues[1])?.time }.getOrNull() ?: return null
        return t to m.groupValues[2].takeUnless { it == "unknown" }.orEmpty()
    }

    /** Recordings from Phone 1.7.0–1.7.1 (kept inside the app) move to Recordings/Call. */
    private fun migrate(ctx: Context) {
        val old = File(ctx.getExternalFilesDir(null) ?: return, "Recordings")
        old.listFiles()?.filter { it.name.endsWith(".m4a") }?.forEach { f ->
            val base = f.name.removeSuffix(".m4a")
            val at = base.substringBefore('_').toLongOrNull() ?: f.lastModified()
            val num = base.substringAfter('_', "").takeUnless { it == "unknown" }.orEmpty()
            if (publish(ctx, f, Recorder.fileName(num.ifEmpty { "Call" }, at, num)) != null) f.delete()
        }
    }

    /**
     * The recording made during this call. The call log's time is when the call started (dialling or
     * ringing) and its duration is the talk time, so a recording starts within that, plus ringing.
     * Calls that never connected have no recording.
     */
    fun forCall(list: List<Recording>, number: String, callStart: Long, durationSec: Long): Recording? {
        if (durationSec <= 0) return null
        return list.filter {
            it.start >= callStart - 3_000 && it.start <= callStart + durationSec * 1000 + 90_000 &&
                (number.isBlank() || it.number.isBlank() || com.phone.shatheitguy.data.Numbers.same(it.number, number))
        }.minByOrNull { kotlin.math.abs(it.start - callStart) }
    }

    fun delete(ctx: Context, r: Recording) {
        runCatching { ctx.contentResolver.delete(r.uri, null, null) }
        version++
    }
}
