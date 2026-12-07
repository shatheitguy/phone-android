package com.phone.shatheitguy.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.PhoneStore
import com.phone.shatheitguy.data.RecentGroup
import com.phone.shatheitguy.telecom.Calls
import com.phone.shatheitguy.telecom.Dialer
import com.phone.shatheitguy.telecom.displayName
import com.phone.shatheitguy.telecom.startCallScreen

sealed interface PickPurpose {
    data object Favorite : PickPurpose
    data class AddNumber(val number: String) : PickPurpose
}

sealed interface Route {
    data class Contact(val id: Long) : Route
    data class EditContact(val id: Long?, val number: String? = null) : Route
    data class CallInfo(val group: RecentGroup) : Route
    data class PickContact(val purpose: PickPurpose) : Route
    data object Settings : Route
    data object BlockedList : Route
}

class AppState(private val ctx: Context) {
    private val prefs = AppPrefs.get(ctx)
    private var chosen by mutableStateOf(
        PhoneTab.entries.firstOrNull { it.name == ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("tabName", null) } ?: PhoneTab.Calls,
    )

    /** iOS 27's unified layout (Calls, Contacts, Keypad, Search), or the classic five tabs. */
    val classic: Boolean get() = prefs.flag(ClassicLayout, false)
    val tabs: List<PhoneTab>
        get() = if (classic) listOf(PhoneTab.Favorites, PhoneTab.Recents, PhoneTab.Contacts, PhoneTab.Keypad, PhoneTab.Voicemail)
        else listOf(PhoneTab.Calls, PhoneTab.Contacts, PhoneTab.Keypad, PhoneTab.Search)

    /** The open tab, mapped onto the current layout. */
    val tab: PhoneTab
        get() {
            val t = tabs
            return when {
                chosen in t -> chosen
                chosen == PhoneTab.Calls || chosen == PhoneTab.Search -> PhoneTab.Recents
                else -> PhoneTab.Calls
            }.let { if (it in t) it else t.first() }
        }
    val recentsTab get() = if (classic) PhoneTab.Recents else PhoneTab.Calls

    private val ctxRef = ctx
    /** What's typed on the keypad; kept while you switch tabs. */
    var dial by mutableStateOf("")

    class Entry(val id: Int, val route: Route)
    private var nextId = 0
    val stack = mutableStateListOf<Entry>()

    fun select(t: PhoneTab) {
        chosen = t
        ctxRef.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("tabName", t.name).apply()
    }

    companion object { const val ClassicLayout = "classicLayout" }

    fun push(r: Route) { stack += Entry(nextId++, r) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    fun popTo(keep: Int) { while (stack.size > keep) stack.removeAt(stack.lastIndex) }
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

val LocalApp = staticCompositionLocalOf<AppState> { error("No app state") }
val LocalStore = staticCompositionLocalOf<PhoneStore> { error("No store") }

@Composable
fun PhoneRoot(app: AppState, store: PhoneStore) {
    val updates = rememberUpdateCenter()
    CompositionLocalProvider(LocalApp provides app, LocalStore provides store, LocalUpdates provides updates) {
        val c = LocalIos.current
        BackHandler(enabled = app.stack.isEmpty() && app.tab == PhoneTab.Keypad && app.dial.isNotEmpty()) { app.dial = "" }
        // While a call is on, the green pill sits at the top and the screen moves down under it,
        // so it never covers the buttons in the header.
        Calls.version
        val inCall = Calls.primary != null
        val callGap by androidx.compose.animation.core.animateDpAsState(if (inCall) 46.dp else 0.dp, label = "callGap")
        Box(Modifier.fillMaxSize().background(c.bg)) {
          Box(Modifier.fillMaxSize().padding(top = callGap)) {
            when (app.tab) {
                PhoneTab.Calls -> CallsScreen()
                PhoneTab.Search -> SearchScreen()
                PhoneTab.Favorites -> FavoritesScreen()
                PhoneTab.Recents -> RecentsScreen()
                PhoneTab.Contacts -> ContactsScreen()
                PhoneTab.Keypad -> KeypadScreen()
                PhoneTab.Voicemail -> VoicemailScreen()
            }
            FloatingTabBar(app.tabs, app.tab, store.missed, { app.select(it) }, Modifier.align(Alignment.BottomCenter))
            app.stack.forEach { e ->
                key(e.id) {
                    Page(onBack = { app.stack.remove(e) }) { back ->
                        when (val r = e.route) {
                            is Route.Contact -> ContactCard(r.id, back)
                            is Route.EditContact -> EditContactScreen(r.id, r.number, back)
                            is Route.CallInfo -> CallInfoScreen(r.group, back)
                            is Route.PickContact -> PickContactScreen(r.purpose, back)
                            Route.Settings -> PhoneSettingsScreen(back)
                            Route.BlockedList -> BlockedScreen(back)
                        }
                    }
                }
            }
          }
            ReturnToCall(Modifier.align(Alignment.TopCenter))
            AutoUpdatePrompt("Phone")
            MoveFromOldApp()
        }
    }
}

/** The green pill at the top while a call is going on, like iPhone. */
@Composable
private fun ReturnToCall(modifier: Modifier) {
    val ctx = LocalContext.current
    Calls.version
    val call = Calls.primary
    AnimatedVisibility(call != null, modifier, enter = slideInVertically { -it }, exit = slideOutVertically { -it }) {
        val name = call?.displayName(ctx) ?: ""
        Box(Modifier.statusBarsPadding().padding(top = 4.dp)) {
            Row(
                Modifier.clip(CircleShape).background(CallGreen).tap { startCallScreen(ctx) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PhoneIcons.Handset, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Touch to return to call · $name", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

// ---------- First run: default Phone app and permissions ----------

val RuntimePermissions: Array<String> = buildList {
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.READ_CALL_LOG)
    add(Manifest.permission.WRITE_CALL_LOG)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.WRITE_CONTACTS)
    add(Manifest.permission.READ_PHONE_STATE)
    add(Manifest.permission.READ_PHONE_NUMBERS)
    add(Manifest.permission.ANSWER_PHONE_CALLS)
    if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

fun missingPermissions(ctx: Context) = RuntimePermissions.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

/**
 * Asks once to become the default Phone app (so incoming calls show here), then for access to
 * contacts, recents and calls. "Not Now" lets you use the app anyway.
 */
@Composable
fun SetupGate(resumeTick: Int, onReady: () -> Unit, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val prefs = AppPrefs.get(ctx)
    var isDefault by remember { mutableStateOf(Dialer.isDefault(ctx)) }
    var skippedRole by remember { mutableStateOf(prefs.flag("skippedRole", false)) }
    var asked by remember { mutableStateOf(prefs.flag("askedPermissions", false)) }
    var missing by remember { mutableStateOf(missingPermissions(ctx)) }
    LaunchedEffect(resumeTick) { isDefault = Dialer.isDefault(ctx); missing = missingPermissions(ctx) }
    val perms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        missing = missingPermissions(ctx)
        prefs.setFlag("askedPermissions", true)
        asked = true
        onReady()
    }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefault = Dialer.isDefault(ctx)
        if (!isDefault) { prefs.setFlag("skippedRole", true); skippedRole = true }
        missing = missingPermissions(ctx)
        onReady()
    }
    when {
        !isDefault && !skippedRole -> Welcome(
            title = "Welcome to Phone",
            text = "Make Phone your default phone app to answer calls, see who's calling on the lock screen, and manage blocked numbers.",
            button = "Set as Default Phone App",
            secondary = "Not Now",
            onSecondary = { prefs.setFlag("skippedRole", true); skippedRole = true },
        ) {
            val i = Dialer.roleIntent(ctx)
            if (i != null) role.launch(i) else { prefs.setFlag("skippedRole", true); skippedRole = true }
        }
        missing.isNotEmpty() && !asked -> Welcome(
            title = "Your Calls and Contacts",
            text = "Phone needs access to your contacts, recent calls and phone to show who's calling and to place calls. Nothing leaves your phone.",
            button = "Continue",
        ) { perms.launch(missing.toTypedArray()) }
        else -> content()
    }
}

@Composable
private fun Welcome(title: String, text: String, button: String, secondary: String? = null, onSecondary: () -> Unit = {}, onContinue: () -> Unit) {
    val c = LocalIos.current
    Column(
        Modifier.fillMaxSize().background(c.bg).systemBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppGlyph()
        Spacer(Modifier.height(24.dp))
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(text, fontSize = 17.sp, color = c.secondary, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 520.dp))
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp)).background(systemAccent()).tap(onClick = onContinue),
            contentAlignment = Alignment.Center,
        ) { Text(button, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
        if (secondary != null) {
            Spacer(Modifier.height(10.dp))
            Text(secondary, color = systemAccent(), fontSize = 17.sp, modifier = Modifier.tap(onClick = onSecondary).padding(12.dp))
        }
    }
}

@Composable
fun AppGlyph() {
    Box(
        Modifier.size(96.dp).clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFFFFB443), Color(0xFFFF5E7E), Color(0xFF8A5CFF)))),
        contentAlignment = Alignment.Center,
    ) { Icon(PhoneIcons.Handset, null, tint = Color.White, modifier = Modifier.size(54.dp)) }
}

fun openAppSettings(ctx: Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }
}
