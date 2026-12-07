package com.phone.shatheitguy.ui

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.AppLock
import com.phone.shatheitguy.MainActivity
import com.phone.shatheitguy.data.Account
import com.phone.shatheitguy.data.Blocked
import com.phone.shatheitguy.data.Nextcloud
import com.phone.shatheitguy.telecom.CallService
import com.phone.shatheitguy.telecom.Dialer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PhoneSettingsScreen(back: () -> Unit) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val prefs = AppPrefs.get(ctx)
    var tick by remember { mutableIntStateOf(0) }
    val isDefault = remember(tick) { Dialer.isDefault(ctx) }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    var incoming by remember { mutableIntStateOf(prefs.int(CallService.PrefIncomingStyle, 1)) }
    val nm = ctx.getSystemService(NotificationManager::class.java)
    // As the default Phone app, Phone opens the call screen itself, so it doesn't need full-screen
    // notifications (Android turns them off again after each update of a sideloaded app).
    val canFullScreen = remember(tick, isDefault) { isDefault || Build.VERSION.SDK_INT < 34 || nm?.canUseFullScreenIntent() == true }
    val notifications = remember(tick) { nm?.areNotificationsEnabled() == true }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1500); tick++ } }

    SettingsPage("Settings", back) {
        item {
            SettingsGroup(
                header = "Default Phone App",
                footer = if (isDefault) "Phone answers your calls, shows who's calling on the lock screen and manages blocked numbers."
                else "Make Phone the default to see incoming calls here and to block numbers.",
            ) {
                SettingsRow(
                    if (isDefault) "Phone Is Your Default" else "Set as Default Phone App",
                    titleColor = if (isDefault) c.label else systemAccent(),
                    chevron = !isDefault, last = true,
                    trailing = { if (isDefault) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                    onClick = if (isDefault) null else ({ Dialer.roleIntent(ctx)?.let { role.launch(it) } ?: openDefaultApps(ctx) }),
                )
            }
        }
        if (!canFullScreen || !notifications) {
            item {
                SettingsGroup(header = "Needs Attention", footer = "Without these, incoming calls can't show over the lock screen.") {
                    if (!notifications) SettingsRow("Allow Notifications", titleColor = c.red, last = canFullScreen) { openNotificationSettings(ctx) }
                    if (!canFullScreen) SettingsRow("Allow Full-Screen Calls", titleColor = c.red, last = true) {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
                        }.onFailure { openAppSettings(ctx) }
                    }
                }
            }
        }
        item {
            SettingsGroup(header = "Calls", footer = "Banner shows incoming calls at the top of the screen while you're in an app. Calls always fill the screen when it's locked. Turn on Full Screen on Home Screen (Usage Access) to get the full call screen when you're on the home screen too. Slide to Answer shows the iPhone slider on the lock screen instead of the Accept button; press the power button twice to decline.") {
                listOf("Full Screen", "Banner").forEachIndexed { i, label ->
                    SettingsRow(
                        label, chevron = false,
                        trailing = { if (incoming == i) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                    ) { incoming = i; prefs.putInt(CallService.PrefIncomingStyle, i) }
                }
                if (incoming == 1) {
                    val homeOk = remember(tick) { com.phone.shatheitguy.telecom.HomeScreen.allowed(ctx) }
                    SettingsRow("Full Screen on Home Screen", value = if (homeOk) "On" else "Off") {
                        runCatching {
                            ctx.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                        }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
                    }
                }
                val slide = prefs.flag(SlideToAnswerPref, true)
                SettingsToggle("Slide to Answer When Locked", slide) { prefs.setFlag(SlideToAnswerPref, it) }
                SettingsRow("Calling Accounts") {
                    runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS)) }
                        .onFailure { runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) } }
                }
                SettingsRow("Call Settings", last = true) {
                    runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }
                }
            }
        }
        item { CallRecordingSettings(tick) }
        item {
            SettingsGroup(header = "Blocking", footer = if (Blocked.supported(ctx)) null else "Make Phone your default phone app to manage blocked numbers.") {
                SettingsRow("Blocked Contacts", last = true, onClick = if (Blocked.supported(ctx)) ({ app.push(Route.BlockedList) }) else null)
            }
        }
        item {
            SettingsGroup(header = "Contacts") {
                val byLast = prefs.flag(MainActivity.SortByLast, false)
                SettingsToggle("Sort by Last Name", byLast, last = true) {
                    prefs.setFlag(MainActivity.SortByLast, it)
                    store.sortByLast = it
                    store.reloadContacts()
                }
            }
        }
        item { NextcloudSettings(tick) }
        item {
            SettingsGroup(
                header = "Layout",
                footer = "Unified puts Favorites, recent calls and voicemail together in Calls, like iOS 27. Classic has separate Favorites, Recents and Voicemail tabs.",
            ) {
                val classic = prefs.flag(AppState.ClassicLayout, false)
                listOf("Unified", "Classic").forEachIndexed { i, label ->
                    SettingsRow(
                        label, chevron = false, last = i == 1,
                        trailing = { if (classic == (i == 1)) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                    ) { prefs.setFlag(AppState.ClassicLayout, i == 1) }
                }
            }
        }
        item { SettingsGroup(header = "Appearance", footer = "Rotate Screen lets Phone turn sideways with your phone. Off, it stays upright.") { AppearanceRow(prefs); RotateToggle(prefs) } }
        item { AppLockSettings("Phone") }
        commonSettings("Phone", prefs)
        item {
            SettingsGroup(header = "About") {
                SettingsRow("Website") { Updater.openUrl(ctx, Updater.website(ctx.packageName)) }
                SettingsRow("Source Code", last = true) { Updater.openUrl(ctx, Updater.source(ctx.packageName)) }
            }
        }
    }
}

private fun openDefaultApps(ctx: Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
}

private fun openNotificationSettings(ctx: Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }
        .onFailure { openAppSettings(ctx) }
}

/** App Lock never covers the call screen: calls can always be answered and ended. */
@Composable
fun AppLockSettings(appName: String) {
    val ctx = LocalContext.current
    val act = remember {
        var x: Context? = ctx
        while (x is ContextWrapper && x !is Activity) x = x.baseContext
        x as? Activity
    }
    var on by remember { mutableStateOf(AppLock.enabled(ctx)) }
    var after by remember { mutableStateOf(AppLock.after(ctx)) }
    val available = remember { AppLock.available(ctx) }
    SettingsGroup(
        header = "App Lock",
        footer = if (!available) "Set up a fingerprint, face unlock, PIN, pattern or password in your phone's settings to use App Lock."
        else "$appName asks for your fingerprint, face, PIN, pattern or password when you open it. Incoming and ongoing calls are never locked.",
    ) {
        SettingsToggle("Lock $appName", on, last = !on) { want ->
            if (!available) {
                android.widget.Toast.makeText(ctx, "Set up a screen lock in your phone's settings first.", android.widget.Toast.LENGTH_SHORT).show()
                return@SettingsToggle
            }
            val a = act ?: return@SettingsToggle
            AppLock.setEnabled(a, want) { ok -> if (ok) on = want }
        }
        if (on) {
            AppLock.After.entries.forEachIndexed { i, opt ->
                SettingsRow(
                    opt.label, chevron = false, last = i == AppLock.After.entries.lastIndex,
                    trailing = { if (after == opt) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                ) { after = opt; AppLock.setAfter(ctx, opt) }
            }
        }
    }
}

@Composable
fun BlockedScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var adding by remember { mutableStateOf(false) }
    suspend fun reload() { list = withContext(Dispatchers.IO) { Blocked.list(ctx) } }
    LaunchedEffect(Unit) { reload() }
    SettingsPage("Blocked Contacts", back) {
        item {
            SettingsGroup(footer = "You won't get phone calls or messages from people on this list.") {
                if (list.isEmpty()) SettingsRow("No Blocked Numbers", chevron = false)
                list.forEach { (_, n) ->
                    val name = LocalStore.current.contactFor(n)?.name
                    SettingsRow(
                        name ?: com.phone.shatheitguy.telecom.Dialer.format(ctx, n), value = if (name != null) com.phone.shatheitguy.telecom.Dialer.format(ctx, n) else null,
                        chevron = false, trailing = {
                            Spacer(Modifier.width(10.dp))
                            Text("Unblock", fontSize = 15.sp, color = LocalIos.current.red, modifier = Modifier.tap {
                                scope.launch { withContext(Dispatchers.IO) { Blocked.unblock(ctx, n) }; reload() }
                            })
                        },
                    )
                }
                SettingsRow("Add New…", titleColor = systemAccent(), chevron = false, last = true) { adding = true }
            }
        }
    }
    if (adding) {
        InputDialog("Block Number", "", "Block", phone = true, onDismiss = { adding = false }) { n ->
            adding = false
            scope.launch {
                val ok = withContext(Dispatchers.IO) { Blocked.block(ctx, n) }
                if (!ok) app.toast("This number can't be blocked.")
                reload()
            }
        }
    }
}

/** Nextcloud contacts through DAVx5: shows which address books are syncing and opens DAVx5. */
@Composable
private fun NextcloudSettings(tick: Int) {
    val ctx = LocalContext.current
    var books by remember { mutableStateOf<List<Account>?>(null) }
    var installed by remember { mutableStateOf(false) }
    // Re-check every few seconds while Settings is open, so coming back from DAVx5 updates it.
    LaunchedEffect(tick / 4) {
        books = withContext(Dispatchers.IO) { runCatching { Nextcloud.addressBooks(ctx) }.getOrDefault(emptyList()) }
        installed = Nextcloud.installed(ctx)
    }
    val list = books ?: return
    SettingsGroup(
        header = "Nextcloud Contacts",
        footer = if (list.isNotEmpty()) "Nextcloud contacts are part of the phone's contacts, so they show here, in Messages and in every other app. Choose a Nextcloud address book when you save a new contact to keep it on your server."
        else "DAVx5 syncs your Nextcloud contacts into the phone. Sign in with your Nextcloud address and an app password (Nextcloud > Settings > Security), then turn on contacts. They appear here and in every app, even offline.",
    ) {
        list.forEach { b -> SettingsRow(b.label, value = "Syncing", chevron = false) }
        SettingsRow(
            when { !installed -> "Get DAVx5"; list.isEmpty() -> "Set Up in DAVx5"; else -> "Open DAVx5" },
            titleColor = systemAccent(), last = true,
        ) { Nextcloud.open(ctx) }
    }
}
