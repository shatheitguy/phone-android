package com.phone.shatheitguy.ui

import android.media.MediaPlayer
import android.telecom.TelecomManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.CallLogRepo
import com.phone.shatheitguy.data.ContactSummary
import com.phone.shatheitguy.data.Numbers
import com.phone.shatheitguy.data.Recents
import com.phone.shatheitguy.data.T9
import com.phone.shatheitguy.telecom.Dialer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CallsFilter(val label: String) { All("All"), Missed("Missed"), Voicemail("Voicemail") }

/** One list for recent calls and voicemails, newest first. */
private sealed interface CallsItem {
    val date: Long
    val key: String
    data class Call(val g: com.phone.shatheitguy.data.RecentGroup) : CallsItem { override val date get() = g.first.date; override val key get() = "c${g.first.id}" }
    data class Vm(val v: Voicemail) : CallsItem { override val date get() = v.date; override val key get() = "v${v.id}" }
}

/**
 * The iOS 27 Calls tab: favorites as big round tiles at the top, then recent calls and voicemails
 * together, with a filter menu in the corner.
 */
@Composable
fun CallsScreen() {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf(CallsFilter.All) }
    var menu by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var voicemails by remember { mutableStateOf<List<Voicemail>>(emptyList()) }
    var playing by remember { mutableStateOf<Long?>(null) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(Unit) { onDispose { player[0]?.release() } }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { CallLogRepo.markMissedRead(ctx) }
        runCatching { ctx.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
        store.reloadCalls()
        voicemails = withContext(Dispatchers.IO) { loadVoicemails(ctx) }
    }
    val favs = remember(store.contacts) { store.contacts.filter { it.starred } }
    val multiSim = remember { Dialer.lines(ctx).size > 1 }
    val items = remember(store.calls, voicemails, filter) {
        val calls = when (filter) {
            CallsFilter.All -> store.calls
            CallsFilter.Missed -> store.calls.filter { it.missed }
            CallsFilter.Voicemail -> emptyList()
        }
        val vms = if (filter == CallsFilter.Missed) emptyList() else voicemails
        (Recents.group(calls).map { CallsItem.Call(it) } + vms.map { CallsItem.Vm(it) }).sortedByDescending { it.date }
    }
    var chooseFor by remember { mutableStateOf<ContactSummary?>(null) }
    // Edit: tap circles, or drag down them, then delete those calls.
    var editing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val targets = rememberDragSelectTargets()
    val callKeys = remember(items) { items.filterIsInstance<CallsItem.Call>().map { it.key } }
    fun endEdit() { editing = false; picked = emptySet() }
    androidx.activity.compose.BackHandler(enabled = editing) { endEdit() }
    DisposableEffect(editing) { app.hideTabBar = editing; onDispose { app.hideTabBar = false } }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        // Like iOS Recents: Edit, the All / Missed switch, and the filter menu.
        Box(Modifier.fillMaxWidth().statusBarsPadding().height(58.dp).padding(horizontal = 16.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) {
                if (editing) GlassPill("Done", color = systemAccent()) { endEdit() }
                else GlassPill("Edit") { editing = true; picked = emptySet() }
            }
            Box(Modifier.align(Alignment.Center)) {
                GlassSegmented(listOf("All", "Missed"), if (filter == CallsFilter.Missed) 1 else 0) {
                    filter = if (it == 1) CallsFilter.Missed else CallsFilter.All
                }
            }
            Box(Modifier.align(Alignment.CenterEnd)) {
                GlassCircle(IosIcons.Filter, tint = if (filter == CallsFilter.Voicemail) systemAccent() else null) { menu = true }
                val updateAction = rememberUpdateAction()
                IosMenu(menu, { menu = false }, buildList {
                    add(MenuAction("All Calls", PhoneIcons.Handset, checked = filter == CallsFilter.All) { filter = CallsFilter.All })
                    add(MenuAction("Missed", PhoneIcons.Incoming, checked = filter == CallsFilter.Missed) { filter = CallsFilter.Missed })
                    add(MenuAction("Voicemail", PhoneIcons.Voicemail, checked = filter == CallsFilter.Voicemail) { filter = CallsFilter.Voicemail })
                    add(MenuAction("Call Voicemail", PhoneIcons.Voicemail, divider = true) { Dialer.callVoicemail(ctx) })
                    add(MenuAction("New Contact", PhoneIcons.PersonAdd) { app.push(Route.EditContact(null)) })
                    add(MenuAction("Classic Layout", PhoneIcons.Keypad) { AppPrefs.get(ctx).setFlag(AppState.ClassicLayout, true) })
                    add(MenuAction("Clear All Recents", IosIcons.Trash, destructive = true, divider = true) { confirmClear = true })
                    add(MenuAction("Settings", IosIcons.Sliders, divider = true) { app.push(Route.Settings) })
                    add(updateAction)
                })
            }
        }
        Text(
            when { editing && picked.isNotEmpty() -> "${picked.size} Selected"; filter == CallsFilter.Voicemail -> "Voicemail"; else -> "Recents" },
            fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label, letterSpacing = (-0.5).sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
        )
        if (!store.canCalls) {
            EmptyState("No Access to Calls", "Allow Phone to read your call history to see it here.", "Allow Access") { openAppSettings(ctx) }
            return@Column
        }
        LazyColumn(
            Modifier.fillMaxSize().dragToSelect(editing, listState, targets, callKeys, picked, { picked = it }),
            state = listState,
            contentPadding = PaddingValues(bottom = TabBarSpace + if (editing) 80.dp else 20.dp),
        ) {
            if (filter == CallsFilter.All && store.canContacts && !editing) {
                item(key = "favs") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(favs, key = { it.id }) { k ->
                            FavoriteTile(k, onInfo = { app.push(Route.Contact(k.id)) }) {
                                if (k.numbers.size > 1) chooseFor = k else k.numbers.firstOrNull()?.let { Dialer.call(ctx, it) } ?: app.push(Route.Contact(k.id))
                            }
                        }
                        item(key = "add") { AddFavoriteTile { app.push(Route.PickContact(PickPurpose.Favorite)) } }
                    }
                    Divider(0.dp)
                }
            }
            if (filter == CallsFilter.Voicemail && voicemails.isEmpty()) {
                item { VoicemailEmpty() }
            } else if (items.isEmpty() && store.callsLoaded) {
                item { EmptyState(if (filter == CallsFilter.Missed) "No Missed Calls" else "No Recent Calls", "Calls you make and receive will appear here.") }
            }
            items(items, key = { it.key }) { it ->
                when (it) {
                    is CallsItem.Call -> if (editing) {
                        val k = it.key
                        RecentRow(it.g, multiSim, Modifier.selectTarget(targets, k), select = k in picked) {
                            picked = if (k in picked) picked - k else picked + k
                        }
                    } else RecentRow(it.g, multiSim)
                    is CallsItem.Vm -> VoicemailRow(it.v, playing == it.v.id) {
                        player[0]?.release(); player[0] = null
                        if (playing == it.v.id) { playing = null } else {
                            player[0] = runCatching {
                                MediaPlayer().apply { setDataSource(ctx, it.v.uri); setOnCompletionListener { playing = null }; prepare(); start() }
                            }.getOrNull()
                            playing = if (player[0] != null) it.v.id else null
                        }
                    }
                }
            }
        }
    }
        // Edit bar, like Messages: Clear All on the left, delete the chosen calls on the right.
        if (editing) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassPill("Clear All") { confirmClear = true }
                Spacer(Modifier.weight(1f))
                val on = picked.isNotEmpty()
                GlassCircle(IosIcons.Trash, tint = if (on) c.red else c.tertiary, enabled = on) {
                    val ids = items.filterIsInstance<CallsItem.Call>().filter { it.key in picked }.flatMap { it.g.calls.map { e -> e.id } }
                    scope.launch { withContext(Dispatchers.IO) { CallLogRepo.delete(ctx, ids) }; store.reloadCalls(); endEdit() }
                }
            }
        }
    }
    chooseFor?.let { k ->
        ActionSheet(k.name, k.numbers.map { n -> MenuAction(Dialer.format(ctx, n), PhoneIcons.Handset) { Dialer.call(ctx, n) } }) { chooseFor = null }
    }
    if (confirmClear) {
        ConfirmDialog("Clear All Recents?", "Your call history will be deleted from this phone.", "Clear", onDismiss = { confirmClear = false }) {
            confirmClear = false
            scope.launch { withContext(Dispatchers.IO) { CallLogRepo.clearAll(ctx) }; store.reloadCalls() }
        }
    }
}

@Composable
private fun FavoriteTile(k: ContactSummary, onInfo: () -> Unit, onClick: () -> Unit) {
    val c = LocalIos.current
    Column(Modifier.width(78.dp).combinedTap(onClick, onInfo), horizontalAlignment = Alignment.CenterHorizontally) {
        Avatar(k.name, k.photo, 72.dp)
        Spacer(Modifier.height(6.dp))
        Text(k.name.substringBefore(' '), fontSize = 13.sp, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun AddFavoriteTile(onClick: () -> Unit) {
    val c = LocalIos.current
    Column(Modifier.width(78.dp).tap(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(c.fill).border(0.5.dp, c.separator, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(PhoneIcons.Plus, null, tint = systemAccent(), modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(6.dp))
        Text("Add", fontSize = 13.sp, color = c.secondary)
    }
}

@Composable
private fun VoicemailRow(v: Voicemail, playing: Boolean, onToggle: () -> Unit) {
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val contact = store.contactFor(v.number)
    Column(Modifier.fillMaxWidth().tap(onClick = onToggle)) {
        Row(Modifier.fillMaxWidth().height(62.dp).padding(start = 34.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(contact?.name, contact?.photo, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(contact?.name ?: Dialer.format(ctx, v.number).ifBlank { "Unknown" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(PhoneIcons.Voicemail, null, tint = c.secondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(v.transcript ?: "Voicemail · ${Recents.timer(v.duration)}", fontSize = 14.sp, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(Fmt.recent(v.date), fontSize = 15.sp, color = c.secondary)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(26.dp).clip(CircleShape).background(systemAccent()), contentAlignment = Alignment.Center) {
                Icon(if (playing) PhoneIcons.Pause else IosIcons.Play, null, tint = Color.White, modifier = Modifier.size(13.dp))
            }
        }
        Divider(86.dp)
    }
}

@Composable
private fun VoicemailEmpty() {
    val ctx = LocalContext.current
    val vm = remember { Dialer.voicemailNumber(ctx) }
    EmptyState(
        "No Voicemail Here",
        "Your carrier keeps your voicemail. Call it to listen to your messages" + (vm?.let { " (${Dialer.format(ctx, it)})" } ?: "") + ".",
        "Call Voicemail",
    ) { Dialer.callVoicemail(ctx) }
}

// ---------- Search ----------

/** The Search tab: contacts and recent calls by name or number, or call what you typed. */
@Composable
fun SearchScreen() {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    var query by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(200); runCatching { focus.requestFocus() } }
    val contacts = remember(store.contacts, query) { if (query.isBlank()) emptyList() else searchContacts(store.contacts, query).take(40) }
    val calls = remember(store.calls, query) {
        val q = T9.plain(query.trim())
        if (q.isEmpty()) emptyList()
        else {
            val digits = Numbers.digitsOnly(q).removePrefix("+")
            Recents.group(store.calls.filter { e ->
                (store.nameFor(e)?.let { T9.plain(it).contains(q, ignoreCase = true) } == true) ||
                    (digits.length >= 3 && Numbers.digitsOnly(e.number).contains(digits))
            }).take(30)
        }
    }
    val multiSim = remember { Dialer.lines(ctx).size > 1 }
    Column(Modifier.fillMaxSize()) {
        LargeTitle("Search") {}
        SearchField(query, { query = it }, "Contacts, Calls and Numbers", Modifier.focusRequester(focus))
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = TabBarSpace + 20.dp)) {
            if (Numbers.dialable(query) && query.none { it.isLetter() }) {
                item(key = "dial") {
                    Row(
                        Modifier.fillMaxWidth().tap { Dialer.call(ctx, query) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(CallGreen), contentAlignment = Alignment.Center) {
                            Icon(PhoneIcons.Handset, null, tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Call ${Dialer.format(ctx, query)}", fontSize = 17.sp, color = systemAccent())
                    }
                    Divider(60.dp)
                }
            }
            if (contacts.isNotEmpty()) {
                item(key = "hc") { SearchHeader("Contacts") }
                items(contacts, key = { "k${it.id}" }) { k -> ContactRow(k) { app.push(Route.Contact(k.id)) } }
            }
            if (calls.isNotEmpty()) {
                item(key = "hr") { SearchHeader("Calls") }
                items(calls, key = { "r${it.first.id}" }) { g -> RecentRow(g, multiSim) }
            }
            if (query.isNotBlank() && contacts.isEmpty() && calls.isEmpty() && !Numbers.dialable(query)) {
                item { EmptyState("No Results", "Nothing matches “$query”.") }
            }
            if (query.isBlank()) {
                item { Text("Find people and calls by name or number.", fontSize = 15.sp, color = c.secondary, modifier = Modifier.padding(20.dp)) }
            }
        }
    }
}

@Composable
private fun SearchHeader(text: String) {
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = LocalIos.current.label, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 6.dp))
}
