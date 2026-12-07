package com.phone.shatheitguy.telecom

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process

/**
 * Whether you're on the home screen (not in an app) right now. Android only tells an app this
 * with Usage Access, which you can turn on in Phone's settings; without it the answer is "no".
 */
object HomeScreen {
    fun allowed(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun showing(ctx: Context): Boolean {
        if (!allowed(ctx)) return false
        return runCatching {
            val home = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName ?: return false
            val usm = ctx.getSystemService(UsageStatsManager::class.java) ?: return false
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - 2 * 60 * 60 * 1000L, now)
            val e = UsageEvents.Event()
            var front: String? = null
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) front = e.packageName
            }
            // Our own call screen may already be starting; anything else in front means an app is open.
            front == home
        }.getOrDefault(false)
    }
}
