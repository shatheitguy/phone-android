package com.phone.shatheitguy.telecom

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.phone.shatheitguy.ui.AppPrefs
import java.io.File

/**
 * Call recording, automatic or with the Record button.
 *
 * When Phone is installed as a system app (the Magisk module on a rooted phone) it records the call
 * itself: both sides, clear. Otherwise it records the microphone, which hears you clearly and the other
 * person best on speaker; the Recording Helper (an accessibility service) keeps Android from muting it.
 */
object Recorder {
    /** Settings: 0 off, 1 all calls, 2 unknown callers, 3 contacts. */
    const val AutoPref = "recordAuto"
    /** Settings: you read the consent notice. */
    const val NoticePref = "recordNoticeSeen"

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
    private var file: File? = null
    /** Calls automatic recording already looked at (so stopping by hand isn't undone). */
    private val handled = HashSet<Call>()

    val active get() = call != null

    fun dir(ctx: Context): File = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Recordings").apply { mkdirs() }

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
        if (want) start(ctx, p)
    }

    fun toggle(ctx: Context, c: Call) { if (call === c) stop(ctx) else start(ctx, c) }

    fun start(ctx: Context, c: Call): Boolean {
        if (active) stop(ctx)
        if (!canRecord(ctx)) return false
        handled += c
        val stamp = System.currentTimeMillis()
        val digits = number(c).filter { it.isDigit() || it == '+' }.ifEmpty { "unknown" }
        val f = File(dir(ctx), "${stamp}_$digits.m4a")
        call = c
        // Let the call service add the microphone to its foreground work before the mic opens.
        Calls.service?.let { CallNotifier.update(it) }
        val sources = buildList {
            if (canRecordClearly(ctx)) add(MediaRecorder.AudioSource.VOICE_CALL)
            add(MediaRecorder.AudioSource.MIC)
            add(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
        }
        for (src in sources) {
            val r = runCatching { open(ctx, src, f) }.getOrNull() ?: continue
            rec = r; file = f
            clear = src == MediaRecorder.AudioSource.VOICE_CALL
            startedAt = SystemClock.elapsedRealtime()
            Calls.changed()
            return true
        }
        f.delete()
        call = null
        Calls.service?.let { CallNotifier.update(it) }
        Calls.changed()
        return false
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

    fun stop(ctx: Context) {
        val r = rec
        rec = null
        val f = file
        file = null
        val ok = r != null && runCatching { r.stop() }.isSuccess
        runCatching { r?.release() }
        if (!ok || (f != null && f.length() < 1024)) f?.delete()
        call = null
        Calls.service?.let { CallNotifier.update(it) }
        Calls.changed()
        if (ok && f != null && f.exists()) RecordingsStore.added()
    }

    private fun number(c: Call) = c.details.handle?.schemeSpecificPart.orEmpty()
}

/** A saved recording: when it started and with which number. */
data class Recording(val file: File, val start: Long, val number: String) {
    val name: String get() = file.name
}

/** The recordings on disk, matched to calls by number and time. */
object RecordingsStore {
    var version by mutableLongStateOf(0L)
        private set

    fun added() { version++ }

    fun all(ctx: Context): List<Recording> =
        (Recorder.dir(ctx).listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".m4a") }
            .mapNotNull { f ->
                val base = f.name.removeSuffix(".m4a")
                val start = base.substringBefore('_').toLongOrNull() ?: return@mapNotNull null
                Recording(f, start, base.substringAfter('_', "").takeUnless { it == "unknown" }.orEmpty())
            }
            .sortedByDescending { it.start }

    /** The recording made during a call that started at [callStart] and lasted [durationSec]. */
    fun forCall(list: List<Recording>, number: String, callStart: Long, durationSec: Long): Recording? =
        list.firstOrNull {
            it.start >= callStart - 5_000 && it.start <= callStart + durationSec * 1000 + 60_000 &&
                (number.isBlank() || it.number.isBlank() || com.phone.shatheitguy.data.Numbers.same(it.number, number))
        }

    fun delete(r: Recording) { r.file.delete(); version++ }
}
