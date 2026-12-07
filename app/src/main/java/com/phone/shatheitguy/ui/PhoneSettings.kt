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
    val incoming = remember(tick) { prefs.int(CallService.PrefIncomingStyle, 1) }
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
            SettingsGroup(header = "Calls") {
                SettingsRow("Incoming Calls", value = if (incoming == 1) "Banner" else "Full Screen") { app.push(Route.IncomingCalls) }
                SettingsRow("Call Recording", value = recordingSummary(com.phone.shatheitguy.telecom.Recorder.autoMode(ctx).also { tick })) { app.push(Route.CallRecording) }
                SettingsRow("Blocked Contacts", onClick = if (Blocked.supported(ctx)) ({ app.push(Route.BlockedList) }) else null)
                SettingsRow("Calling Accounts") {
                    runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS)) }
                        .onFailure { runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) } }
                }
                SettingsRow("Call Settings", last = true) {
                    runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) }
                }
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
                header = "Display",
                footer = "Unified puts Favorites, recent calls and voicemail together in Calls, like iOS 27. Classic has separate Favorites, Recents and Voicemail tabs. Rotate Screen lets Phone turn sideways with your phone.",
            ) {
                AppearanceRow(prefs)
                val classic = prefs.flag(AppState.ClassicLayout, false)
                var layoutMenu by remember { mutableStateOf(false) }
                SettingsRow("Layout", value = if (classic) "Classic" else "Unified") { layoutMenu = true }
                if (layoutMenu) ActionSheet("Layout", listOf(
                    MenuAction("Unified", null, checked = !classic) { prefs.setFlag(AppState.ClassicLayout, false) },
                    MenuAction("Classic", null, checked = classic) { prefs.setFlag(AppState.ClassicLayout, true) },
                )) { layoutMenu = false }
                RotateToggle(prefs)
            }
        }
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


/** Settings ▸ Incoming Calls: how a call shows up, and the lock screen slider. */
@Composable
fun IncomingCallsScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = AppPrefs.get(ctx)
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1500); tick++ } }
    var incoming by remember { mutableIntStateOf(prefs.int(CallService.PrefIncomingStyle, 1)) }
    SettingsPage("Incoming Calls", back) {
        item {
            SettingsGroup(
                footer = "Banner shows incoming calls at the top of the screen while you're in an app. Calls always fill the screen when the phone is locked." +
                    if (incoming == 1) " Full Screen on Home Screen (Usage Access) shows the full call screen when you're on the home screen too." else "",
            ) {
                listOf("Full Screen", "Banner").forEachIndexed { i, label ->
                    SettingsRow(
                        label, chevron = false, last = i == 1 && incoming != 1,
                        trailing = { if (incoming == i) Text("✓", fontSize = 17.sp, color = systemAccent()) },
                    ) { incoming = i; prefs.putInt(CallService.PrefIncomingStyle, i) }
                }
                if (incoming == 1) {
                    val homeOk = remember(tick) { com.phone.shatheitguy.telecom.HomeScreen.allowed(ctx) }
                    SettingsRow("Full Screen on Home Screen", value = if (homeOk) "On" else "Off", last = true) {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                        }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }
                    }
                }
            }
        }
        item {
            SettingsGroup(footer = "Shows the iPhone slider on the lock screen instead of the Accept button. Press the power button twice to decline.") {
                SettingsToggle("Slide to Answer When Locked", prefs.flag(SlideToAnswerPref, true), last = true) { prefs.setFlag(SlideToAnswerPref, it) }
            }
        }
    }
}
