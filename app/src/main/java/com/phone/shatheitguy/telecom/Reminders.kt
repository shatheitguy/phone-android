package com.phone.shatheitguy.telecom

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.phone.shatheitguy.R

/** "Remind Me" on an incoming call: a notification later that calls them back with one tap. */
object Reminders {
    private const val Ch = "call_reminders"
    private const val ExtraName = "name"
    private const val ExtraNumber = "number"

    fun schedule(ctx: Context, name: String, number: String, inMillis: Long) {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra(ExtraName, name).putExtra(ExtraNumber, number)
        val pi = PendingIntent.getBroadcast(ctx, number.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + inMillis, pi)
    }

    internal fun show(ctx: Context, name: String, number: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(Ch, "Call Reminders", NotificationManager.IMPORTANCE_HIGH))
        val call = PendingIntent.getActivity(
            ctx, number.hashCode(),
            Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(ctx, Ch)
            .setSmallIcon(R.drawable.ic_stat_call)
            .setContentTitle("Call $name")
            .setContentText("You asked to be reminded to call back.")
            .setContentIntent(call)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        runCatching { nm.notify(number.hashCode(), n) }
    }

    class ReminderReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            val number = intent.getStringExtra(ExtraNumber) ?: return
            show(ctx, intent.getStringExtra(ExtraName) ?: number, number)
        }
    }
}
