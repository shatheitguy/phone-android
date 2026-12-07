package com.phone.shatheitguy.telecom

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.telecom.Call
import com.phone.shatheitguy.CallActivity
import com.phone.shatheitguy.R

/** The incoming-call notification (full screen over the lock screen) and the ongoing-call one. */
object CallNotifier {
    private const val ChIncoming = "incoming_calls"
    private const val ChOngoing = "ongoing_calls"
    /** An incoming call that already fills the screen: listed, but no pop-up banner. */
    private const val ChIncomingQuiet = "incoming_calls_quiet"
    private const val Id = 1
    const val ActionDecline = "com.phone.shatheitguy.DECLINE"
    const val ActionHangUp = "com.phone.shatheitguy.HANG_UP"
    const val ActionMute = "com.phone.shatheitguy.MUTE"
    const val ActionSpeaker = "com.phone.shatheitguy.SPEAKER"

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(ChIncoming, "Incoming Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                // The phone rings and vibrates by itself (Telecom); the notification stays quiet.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        runCatching { nm.deleteNotificationChannel("incoming_calls_island") }
        nm.createNotificationChannel(
            NotificationChannel(ChIncomingQuiet, "Incoming Calls (Full Screen)", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(ChOngoing, "Ongoing Calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    private fun locked(ctx: Context) =
        ctx.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true ||
            ctx.getSystemService(android.os.PowerManager::class.java)?.isInteractive != true

    fun cancel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(Id)
    }

    /**
     * Shows the call notification. Android only accepts the call style (big Answer / Hang Up
     * buttons) from a foreground service, so the call service runs in the foreground while there
     * are calls. If Android still says no, a plain notification with the same buttons goes up.
     */
    fun update(service: android.app.Service) {
        val nm = service.getSystemService(NotificationManager::class.java) ?: return
        val ringing = Calls.ringing
        val primary = Calls.primary
        if (ringing == null && primary == null) {
            runCatching { service.stopForeground(android.app.Service.STOP_FOREGROUND_REMOVE) }
            nm.cancel(Id)
            return
        }
        fun build(plain: Boolean) = if (ringing != null) incoming(service, ringing, plain) else ongoing(service, primary!!, plain)
        val fg = runCatching {
            val n = build(plain = false)
            val phone = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            if (Build.VERSION.SDK_INT >= 30) {
                val mic = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (!Recorder.active || runCatching { service.startForeground(Id, n, phone or mic) }.isFailure)
                    service.startForeground(Id, n, phone)
            } else service.startForeground(Id, n)
        }.isSuccess
        if (!fg) {
            runCatching { nm.notify(Id, build(plain = false)) }.onFailure {
                runCatching { nm.notify(Id, build(plain = true)) }
            }
        }
    }

    private fun screen(ctx: Context, answer: Boolean): PendingIntent {
        val i = CallActivity.intent(ctx).apply { if (answer) action = CallActivity.ActionAnswer }
        return PendingIntent.getActivity(ctx, if (answer) 2 else 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun broadcast(ctx: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, action.hashCode(), Intent(ctx, CallActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun person(ctx: Context, call: Call): Person {
        val b = Person.Builder().setName(call.displayName(ctx)).setImportant(true)
        Calls.caller(call)?.photo?.let { runCatching { b.setIcon(Icon.createWithContentUri(Uri.parse(it))) } }
        return b.build()
    }

    private fun incoming(ctx: Context, call: Call, plain: Boolean): Notification {
        val full = screen(ctx, answer = false)
        val answer = screen(ctx, answer = true)
        val decline = broadcast(ctx, ActionDecline)
        // While you use the phone: a banner. Locked: the full call screen (the full-screen intent)
        // with no banner on top of it. Once the call screen is showing, the notification stays quiet.
        val quiet = Calls.screenShowing || (Calls.ringingFullScreen && !locked(ctx))
        val b = Notification.Builder(ctx, if (quiet) ChIncomingQuiet else ChIncoming)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(call.displayName(ctx))
            .setContentText(if (Calls.top.size > 1) "Call waiting" else "Incoming call")
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            // Updates (a contact photo arriving, audio changes) must not pop the banner up again.
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(full)
            .setColor(0xFF34C759.toInt())
        b.setFullScreenIntent(full, true)
        if (Build.VERSION.SDK_INT >= 31 && !plain) {
            b.setStyle(Notification.CallStyle.forIncomingCall(person(ctx, call), decline, answer))
        } else {
            b.addAction(Notification.Action.Builder(null, "Decline", decline).build())
            b.addAction(Notification.Action.Builder(null, "Answer", answer).build())
        }
        return b.build()
    }

    private fun ongoing(ctx: Context, call: Call, plain: Boolean): Notification {
        val st = call.stateOf()
        val text = when (st) {
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_NEW -> "Calling…"
            Call.STATE_HOLDING -> "On hold"
            Call.STATE_SELECT_PHONE_ACCOUNT -> "Choose a line"
            else -> "Ongoing call"
        }
        val b = Notification.Builder(ctx, ChOngoing)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle(call.displayName(ctx))
            .setContentText(text)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(screen(ctx, answer = false))
            .setColor(0xFF34C759.toInt())
        // Mute and Speaker too, so the call can be worked from the notification.
        if (st == Call.STATE_ACTIVE || st == Call.STATE_HOLDING) {
            val muted = Calls.audio?.isMuted == true
            val speaker = Calls.audio?.route == android.telecom.CallAudioState.ROUTE_SPEAKER
            b.addAction(Notification.Action.Builder(null, if (muted) "Unmute" else "Mute", broadcast(ctx, ActionMute)).build())
            b.addAction(Notification.Action.Builder(null, if (speaker) "Speaker Off" else "Speaker", broadcast(ctx, ActionSpeaker)).build())
        }
        if (Build.VERSION.SDK_INT >= 31 && !plain) {
            b.setStyle(Notification.CallStyle.forOngoingCall(person(ctx, call), broadcast(ctx, ActionHangUp)))
        } else {
            b.addAction(Notification.Action.Builder(null, "Hang Up", broadcast(ctx, ActionHangUp)).build())
        }
        com.phone.shatheitguy.ui.LiveUpdate.promote(b, null)
        val connected = call.details.connectTimeMillis
        if (st == Call.STATE_ACTIVE && connected > 0) {
            b.setUsesChronometer(true).setShowWhen(true).setWhen(connected)
        }
        return b.build()
    }
}

/** Decline and Hang Up from the notification. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            CallNotifier.ActionDecline -> Calls.ringing?.reject(false, null)
            CallNotifier.ActionHangUp -> (Calls.active ?: Calls.primary)?.disconnect()
            CallNotifier.ActionMute -> Calls.service?.mute(Calls.audio?.isMuted != true)
            CallNotifier.ActionSpeaker -> Calls.service?.route(
                if (Calls.audio?.route == android.telecom.CallAudioState.ROUTE_SPEAKER) android.telecom.CallAudioState.ROUTE_WIRED_OR_EARPIECE
                else android.telecom.CallAudioState.ROUTE_SPEAKER,
            )
        }
    }
}
