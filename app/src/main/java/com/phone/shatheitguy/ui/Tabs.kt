package com.phone.shatheitguy.ui

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.provider.VoicemailContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.Blocked
import com.phone.shatheitguy.data.CallEntry
import com.phone.shatheitguy.data.CallLogRepo
import com.phone.shatheitguy.data.ContactSummary
import com.phone.shatheitguy.data.ContactsRepo
import com.phone.shatheitguy.data.RecentGroup
import com.phone.shatheitguy.data.Recents
import com.phone.shatheitguy.telecom.Dialer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- Favorites ----------

@Composable
fun FavoritesScreen() {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf<ContactSummary?>(null) }
    val favs = remember(store.contacts) { store.contacts.filter { it.starred } }
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Favorites") {
            if (favs.isNotEmpty()) GlassPill(if (editing) "Done" else "Edit") { editing = !editing }
            GlassCircle(PhoneIcons.Plus) { app.push(Route.PickContact(PickPurpose.Favorite)) }
        }
        if (favs.isEmpty()) {
            EmptyState(
                "No Favorites", "Add the people you call most to reach them with one tap.",
                if (store.canContacts) "Add Favorite" else "Allow Access",
            ) { if (store.canContacts) app.push(Route.PickContact(PickPurpose.Favorite)) else openAppSettings(ctx) }
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TabBarSpace + 20.dp)) {
            items(favs, key = { it.id }) { k ->
                Column(Modifier.fillMaxWidth().tap {
                    if (editing) return@tap
                    if (k.numbers.size > 1) choose = k else k.numbers.firstOrNull()?.let { Dialer.call(ctx, it) } ?: app.push(Route.Contact(k.id))
                }) {
                    Row(Modifier.fillMaxWidth().height(64.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (editing) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).background(c.red).tap {
                                    scope.launch { withContext(Dispatchers.IO) { ContactsRepo.setStarred(ctx, k.id, false) }; store.reloadContacts() }
                                },
                                contentAlignment = Alignment.Center,
                            ) { Box(Modifier.size(10.dp, 2.dp).background(Color.White)) }
                            Spacer(Modifier.width(12.dp))
                        }
                        Avatar(k.name, k.photo, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(k.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(PhoneIcons.Handset, null, tint = c.secondary, modifier = Modifier.size(12.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (k.numbers.size > 1) "${k.numbers.size} numbers" else "phone", fontSize = 14.sp, color = c.secondary)
                            }
                        }
                        Icon(IosIcons.Info, null, tint = systemAccent(), modifier = Modifier.size(24.dp).tap { app.push(Route.Contact(k.id)) })
                    }
                    Divider(72.dp)
                }
            }
        }
    }
    choose?.let { k ->
        ActionSheet(k.name, k.numbers.map { n -> MenuAction(Dialer.format(ctx, n), PhoneIcons.Handset) { Dialer.call(ctx, n) } }) { choose = null }
    }
}

// ---------- Recents ----------

@Composable
fun RecentsScreen() {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var missedOnly by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Opening Recents clears the missed-call badge and notification.
        withContext(Dispatchers.IO) { CallLogRepo.markMissedRead(ctx) }
        runCatching { ctx.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
        store.reloadCalls()
    }
    val groups = remember(store.calls, missedOnly) { Recents.group(if (missedOnly) store.calls.filter { it.missed } else store.calls) }
    val multiSim = remember { Dialer.lines(ctx).size > 1 }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp)) {
                Segmented(listOf("All", "Missed"), if (missedOnly) 1 else 0, Modifier.align(Alignment.Center)) { missedOnly = it == 1 }
                Box(Modifier.align(Alignment.CenterEnd)) {
                    GlassCircle(IosIcons.More) { menu = true }
                    val updateAction = rememberUpdateAction()
                    IosMenu(menu, { menu = false }, listOf(
                        MenuAction("Unified Layout", PhoneIcons.Handset) { AppPrefs.get(ctx).setFlag(AppState.ClassicLayout, false) },
                        MenuAction("Clear All Recents", IosIcons.Trash, destructive = true, divider = true) { confirmClear = true },
                        MenuAction("Settings", IosIcons.Sliders, divider = true) { app.push(Route.Settings) },
                        updateAction,
                    ))
                }
            }
            Text("Recents", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label, letterSpacing = (-0.5).sp, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
        }
        if (!store.canCalls) {
            EmptyState("No Access to Recents", "Allow Phone to read your call history to see it here.", "Allow Access") { openAppSettings(ctx) }
            return@Column
        }
        if (groups.isEmpty()) {
            if (store.callsLoaded) EmptyState(if (missedOnly) "No Missed Calls" else "No Recents", "Calls you make and receive will appear here.")
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TabBarSpace + 20.dp)) {
            items(groups, key = { it.first.id }) { g -> RecentRow(g, multiSim) }
        }
    }
    if (confirmClear) {
        ConfirmDialog("Clear All Recents?", "Your call history will be deleted from this phone.", "Clear", onDismiss = { confirmClear = false }) {
            confirmClear = false
            scope.launch { withContext(Dispatchers.IO) { CallLogRepo.clearAll(ctx) }; store.reloadCalls() }
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val c = LocalIos.current
    Row(modifier.clip(CircleShape).background(if (c.dark) Color(0xFF1C1C1E) else Color(0xFFEEEEF0)).padding(3.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.clip(CircleShape).background(if (on) systemAccent() else Color.Transparent).tap { onSelect(i) }
                    .padding(horizontal = 22.dp, vertical = 7.dp),
            ) { Text(o, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else c.label) }
        }
    }
}

@Composable
internal fun RecentRow(g: RecentGroup, multiSim: Boolean, modifier: Modifier = Modifier, select: Boolean? = null, onSelect: () -> Unit = {}) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val e = g.first
    val contact = store.contactFor(e.number)
    val name = contact?.name ?: e.name ?: if (e.number.isBlank()) "Unknown" else Dialer.format(ctx, e.number)
    val sub = buildList {
        add(
            when {
                e.number.isBlank() -> "No Caller ID"
                contact != null || e.name != null -> e.label?.lowercase() ?: "phone"
                else -> "unknown"
            },
        )
        if (multiSim) Dialer.lineLabel(ctx, e.account)?.let { add(it) }
    }.joinToString(" · ")
    Box {
        Column(
            modifier.fillMaxWidth().combinedTap(
                { if (select != null) onSelect() else if (e.number.isNotBlank()) Dialer.call(ctx, e.number) },
                if (select != null) null else ({ menu = true }),
            ),
        ) {
            Row(Modifier.fillMaxWidth().height(62.dp).padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (select != null) {
                    SelectCircle(select)
                    Spacer(Modifier.width(12.dp))
                }
                Box(Modifier.width(18.dp)) {
                    if (e.outgoing) Icon(PhoneIcons.Outgoing, null, tint = c.secondary, modifier = Modifier.size(14.dp))
                }
                Avatar(contact?.name, contact?.photo, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        name + if (g.count > 1) " (${g.count})" else "", fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        color = if (g.missed || e.blocked) c.red else c.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(if (e.blocked) "blocked" else sub, fontSize = 14.sp, color = c.secondary, maxLines = 1)
                }
                Text(Fmt.recent(e.date), fontSize = 15.sp, color = c.secondary)
                if (select == null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(IosIcons.Info, null, tint = systemAccent(), modifier = Modifier.size(24.dp).tap { app.push(Route.CallInfo(g)) })
                }
            }
            Divider(86.dp)
        }
        IosMenu(menu, { menu = false }, buildList {
            if (e.number.isNotBlank()) {
                addAll(numberMenu(ctx, e.number))
                if (contact == null) add(MenuAction("Create New Contact", PhoneIcons.PersonAdd, divider = true) { app.push(Route.EditContact(null, e.number)) })
            }
            add(MenuAction("Delete from Recents", IosIcons.Trash, destructive = true, divider = true) {
                scope.launch { withContext(Dispatchers.IO) { CallLogRepo.delete(ctx, g.calls.map { it.id }) }; store.reloadCalls() }
            })
        }, spotlight = true)
    }
}

@Composable
fun CallInfoScreen(g: RecentGroup, back: () -> Unit) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    val e = g.first
    val contact = store.contactFor(e.number)
    var blocked by remember { mutableStateOf(false) }
    LaunchedEffect(e.number) { blocked = withContext(Dispatchers.IO) { Blocked.isBlocked(ctx, e.number) } }
    val name = contact?.name ?: e.name ?: if (e.number.isBlank()) "Unknown" else Dialer.format(ctx, e.number)
    // A saved contact gets their full card (the same one as in Contacts), with Edit at the top.
    if (contact != null) { ContactCard(contact.id, back, fromRecents = g); return }
    Column(Modifier.fillMaxSize()) {
        TopBar(back) { if (contact != null) GlassPill("Contact") { app.push(Route.Contact(contact.id)) } }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(contact?.name, contact?.photo, 96.dp)
            Spacer(Modifier.height(10.dp))
            Text(name, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = c.label)
            Spacer(Modifier.height(18.dp))
            GroupCard {
                Text(Fmt.day(e.date), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
                g.calls.forEach { call ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(Fmt.time(call.date), fontSize = 15.sp, color = c.label, modifier = Modifier.width(90.dp))
                        Column(Modifier.weight(1f)) {
                            Text(kind(call), fontSize = 15.sp, color = if (call.missed) c.red else c.label)
                            Recents.duration(call.duration).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 13.sp, color = c.secondary) }
                            Dialer.lineLabel(ctx, call.account)?.let { Text(it, fontSize = 13.sp, color = c.secondary) }
                        }
                        RecordingBadge(call)
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (e.number.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                GroupCard {
                    LabeledRow(e.label?.lowercase() ?: "phone", Dialer.format(ctx, e.number), systemAccent(), last = true) { Dialer.call(ctx, e.number) }
                }
                Spacer(Modifier.height(16.dp))
                GroupCard {
                    SimpleRow("Send Message", systemAccent()) { sms(ctx, e.number) }
                    if (contact == null) {
                        SimpleRow("Create New Contact", systemAccent()) { app.push(Route.EditContact(null, e.number)) }
                        SimpleRow("Add to Existing Contact", systemAccent()) { app.push(Route.PickContact(PickPurpose.AddNumber(e.number))) }
                    }
                    if (Blocked.supported(ctx)) {
                        SimpleRow(if (blocked) "Unblock this Caller" else "Block this Caller", c.red, last = true) {
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { if (blocked) { Blocked.unblock(ctx, e.number); true } else Blocked.block(ctx, e.number) }
                                if (ok) blocked = !blocked else app.toast("This number can't be blocked.")
                            }
                        }
                    } else SimpleRow("Copy Number", systemAccent(), last = true) { numberMenu(ctx, e.number).last().run() }
                }
            }
            Spacer(Modifier.height(16.dp))
            GroupCard {
                SimpleRow("Delete from Recents", c.red, last = true) {
                    scope.launch { withContext(Dispatchers.IO) { CallLogRepo.delete(ctx, g.calls.map { it.id }) }; store.reloadCalls(); back() }
                }
            }
        }
    }
}

internal fun kind(e: CallEntry) = when (e.type) {
    CallEntry.TYPE_INCOMING -> "Incoming Call"
    CallEntry.TYPE_OUTGOING -> if (e.duration > 0) "Outgoing Call" else "Cancelled Call"
    CallEntry.TYPE_MISSED -> "Missed Call"
    CallEntry.TYPE_REJECTED -> "Declined Call"
    CallEntry.TYPE_BLOCKED -> "Blocked Call"
    CallEntry.TYPE_VOICEMAIL -> "Voicemail"
    CallEntry.TYPE_ANSWERED_EXTERNALLY -> "Answered on Another Device"
    else -> "Call"
}

// ---------- Voicemail ----------

internal data class Voicemail(val id: Long, val number: String, val date: Long, val duration: Long, val uri: Uri, val transcript: String?)

@Composable
fun VoicemailScreen() {
    val ctx = LocalContext.current
    val c = LocalIos.current
    val store = LocalStore.current
    val vmNumber = remember { Dialer.voicemailNumber(ctx) }
    var list by remember { mutableStateOf<List<Voicemail>>(emptyList()) }
    var playing by remember { mutableStateOf<Long?>(null) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(Unit) { onDispose { player[0]?.release() } }
    LaunchedEffect(Unit) { list = withContext(Dispatchers.IO) { loadVoicemails(ctx) } }
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Voicemail") {}
        if (list.isNotEmpty()) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(list, key = { it.id }) { v ->
                    val who = store.contactFor(v.number)?.name ?: Dialer.format(ctx, v.number).ifBlank { "Unknown" }
                    Column(Modifier.fillMaxWidth().tap {
                        player[0]?.release(); player[0] = null
                        if (playing == v.id) { playing = null; return@tap }
                        player[0] = runCatching {
                            MediaPlayer().apply { setDataSource(ctx, v.uri); setOnCompletionListener { playing = null }; prepare(); start() }
                        }.getOrNull()
                        playing = if (player[0] != null) v.id else null
                    }) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(systemAccent()), contentAlignment = Alignment.Center) {
                                Icon(if (playing == v.id) PhoneIcons.Pause else IosIcons.Play, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(who, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                                Text(v.transcript ?: Recents.timer(v.duration), fontSize = 14.sp, color = c.secondary, maxLines = 2)
                            }
                            Text(Fmt.recent(v.date), fontSize = 15.sp, color = c.secondary)
                        }
                        Divider(64.dp)
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(PhoneIcons.Voicemail, null, tint = c.tertiary, modifier = Modifier.size(72.dp))
                Spacer(Modifier.height(12.dp))
                Text("Voicemail", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.label)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Your carrier keeps your voicemail. Call it to listen to your messages" + (vmNumber?.let { " (${Dialer.format(ctx, it)})" } ?: "") + ".",
                    fontSize = 15.sp, color = c.secondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(bottom = TabBarSpace + 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.clip(CircleShape).background(CallGreen).tap { Dialer.callVoicemail(ctx) }.padding(horizontal = 28.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PhoneIcons.Handset, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Call Voicemail", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Voicemail Settings", color = systemAccent(), fontSize = 15.sp,
                modifier = Modifier.tap {
                    runCatching { ctx.startActivity(Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL)) }
                        .onFailure { runCatching { ctx.startActivity(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS)) } }
                }.padding(8.dp),
            )
        }
    }
}

/** Visual voicemail, when the carrier supports it. The default Phone app may read it. */
internal fun loadVoicemails(ctx: android.content.Context): List<Voicemail> = runCatching {
    val uri = VoicemailContract.Voicemails.CONTENT_URI
    ctx.contentResolver.query(
        uri,
        arrayOf(
            VoicemailContract.Voicemails._ID, VoicemailContract.Voicemails.NUMBER, VoicemailContract.Voicemails.DATE,
            VoicemailContract.Voicemails.DURATION, VoicemailContract.Voicemails.TRANSCRIPTION, VoicemailContract.Voicemails.HAS_CONTENT,
        ),
        "${VoicemailContract.Voicemails.DELETED}=0", null, "${VoicemailContract.Voicemails.DATE} DESC",
    )?.use { c ->
        buildList {
            while (c.moveToNext()) {
                if (c.getInt(5) != 1) continue
                val id = c.getLong(0)
                add(Voicemail(id, c.getString(1) ?: "", c.getLong(2), c.getLong(3), android.content.ContentUris.withAppendedId(uri, id), c.getString(4)?.ifBlank { null }))
            }
        }
    } ?: emptyList()
}.getOrDefault(emptyList())
