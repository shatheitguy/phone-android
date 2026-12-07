package com.phone.shatheitguy.ui

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.phone.shatheitguy.data.Account
import com.phone.shatheitguy.data.AddressTypes
import com.phone.shatheitguy.data.Blocked
import com.phone.shatheitguy.data.ContactDetail
import com.phone.shatheitguy.data.ContactEdit
import com.phone.shatheitguy.data.ContactSummary
import com.phone.shatheitguy.data.ContactsRepo
import com.phone.shatheitguy.data.EmailTypes
import com.phone.shatheitguy.data.Labeled
import com.phone.shatheitguy.data.Names
import com.phone.shatheitguy.data.Numbers
import com.phone.shatheitguy.data.Recents
import com.phone.shatheitguy.data.PhoneTypes
import com.phone.shatheitguy.data.T9
import com.phone.shatheitguy.telecom.Dialer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which account's contacts are shown; null = all. */
object ContactFilter {
    var account by mutableStateOf<Account?>(null)
}

fun searchContacts(list: List<ContactSummary>, q: String): List<ContactSummary> {
    val query = T9.plain(q.trim())
    if (query.isEmpty()) return list
    val digits = Numbers.digitsOnly(query).removePrefix("+")
    return list.filter { c ->
        T9.plain(c.name).contains(query, ignoreCase = true) ||
            (digits.length >= 3 && c.numbers.any { Numbers.digitsOnly(it).contains(digits) })
    }
}

@Composable
fun ContactsScreen() {
    val app = LocalApp.current
    val store = LocalStore.current
    val c = LocalIos.current
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val accounts = remember(store.contacts) { store.contacts.flatMap { it.accounts }.distinct().sortedBy { it.label } }
    val filter = ContactFilter.account
    val shown = remember(store.contacts, query, filter) {
        searchContacts(store.contacts.filter { filter == null || filter in it.accounts }, query)
    }
    val sections = remember(shown) { shown.groupBy { Names.section(it.name) } }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // Read in the background: a provider query while drawing makes the list stutter.
    val myNameState = produceState(myNameCache, store.contactsVersion) {
        value = withContext(Dispatchers.IO) { if (store.canContacts) runCatching { ContactsRepo.profileName(ctx) }.getOrNull() else null }
        myNameCache = value
    }
    val myName = myNameState.value
    // Select: tap circles, or drag down them like iPhone; then Share or Delete.
    var selecting by remember { mutableStateOf(false) }
    // Like iOS: selecting hides the tab bar, and Share / Delete take its place.
    DisposableEffect(selecting) { app.hideTabBar = selecting; onDispose { app.hideTabBar = false } }
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val targets = rememberDragSelectTargets()
    val order = remember(sections) { sections.values.flatten().map { it.id } }
    fun endSelect() { selecting = false; picked = emptySet() }
    androidx.activity.compose.BackHandler(enabled = selecting) { endSelect() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val title = when {
                selecting && picked.isNotEmpty() -> "${picked.size} Selected"
                selecting -> "Select Contacts"
                filter == null -> "Contacts"
                else -> filter.label
            }
            LargeTitle(title) {
                if (selecting) {
                    GlassPill("Done", color = systemAccent()) { endSelect() }
                    return@LargeTitle
                }
                Box {
                    GlassCircle(IosIcons.More) { menu = true }
                    val updateAction = rememberUpdateAction()
                    IosMenu(menu, { menu = false }, buildList {
                        add(MenuAction("Select", IosIcons.Check) { selecting = true; picked = emptySet() })
                        add(MenuAction("All Contacts", PhoneIcons.People, checked = filter == null, divider = true) { ContactFilter.account = null })
                        accounts.forEach { a -> add(MenuAction(a.label, null, checked = filter == a) { ContactFilter.account = a }) }
                        add(MenuAction("Settings", IosIcons.Sliders, divider = true) { app.push(Route.Settings) })
                        add(updateAction)
                    })
                }
                GlassCircle(PhoneIcons.Plus) { app.push(Route.EditContact(null)) }
            }
            SearchField(query, { query = it })
            Spacer(Modifier.height(8.dp))
            if (!store.canContacts) {
                EmptyState("No Access to Contacts", "Allow Phone to read your contacts to see them here.", "Allow Access") { openAppSettings(ctx) }
                return@Column
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().dragToSelect(selecting, listState, targets, order, picked, { picked = it }),
                contentPadding = PaddingValues(bottom = TabBarSpace + if (selecting) 90.dp else 20.dp),
            ) {
                if (myName != null && query.isEmpty()) {
                    item(key = "me") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(myName, null, 56.dp)
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(myName, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = c.label)
                                Text("My Card", fontSize = 14.sp, color = c.secondary)
                            }
                        }
                        Divider()
                    }
                }
                sections.forEach { (letter, list) ->
                    item(key = "h_$letter") {
                        Text(
                            letter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.secondary,
                            modifier = Modifier.fillMaxWidth().background(c.bg).padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(list, key = { it.id }) { k ->
                        if (selecting) {
                            ContactRow(k, modifier = Modifier.selectTarget(targets, k.id), select = k.id in picked) {
                                picked = if (k.id in picked) picked - k.id else picked + k.id
                            }
                        } else ContactRow(k) { app.push(Route.Contact(k.id)) }
                    }
                }
                item(key = "count") {
                    Text(
                        if (shown.size == 1) "1 Contact" else "${shown.size} Contacts", fontSize = 15.sp, color = c.secondary,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp),
                    )
                }
                if (shown.isEmpty() && query.isNotEmpty()) item { EmptyState("No Results", "No contacts match “$query”.") }
            }
        }
        if (selecting) {
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val on = picked.isNotEmpty()
                GlassPill("Share", enabled = on) {
                    val keys = store.contacts.filter { it.id in picked }.map { it.lookupKey }
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { ContactsRepo.vcards(ctx, keys) }
                        if (f == null) app.toast("Couldn't share these contacts.") else shareFile(ctx, f, "Share Contacts")
                    }
                }
                Spacer(Modifier.weight(1f))
                GlassCircle(IosIcons.Trash, tint = if (on) c.red else c.tertiary, enabled = on) { confirmDelete = true }
            }
        }
        if (confirmDelete) {
            val n = picked.size
            ConfirmDialog(
                if (n == 1) "Delete Contact?" else "Delete $n Contacts?",
                "They'll be removed from this phone and from every account they sync to.",
                "Delete", onDismiss = { confirmDelete = false },
            ) {
                confirmDelete = false
                val gone = store.contacts.filter { it.id in picked }
                scope.launch {
                    withContext(Dispatchers.IO) { gone.forEach { ContactsRepo.delete(ctx, it.id, it.lookupKey) } }
                    store.reloadContacts()
                    endSelect()
                }
            }
        }
        if (!selecting && query.isEmpty() && sections.size > 4) {
            // Like iOS: the whole alphabet down the side. Touch or slide along it to jump; letters with
            // no contacts go to the next one that has some.
            val have = sections.keys.toList()
            AlphabetIndex(AllLetters, Modifier.align(Alignment.CenterEnd).padding(bottom = TabBarSpace / 2)) { l ->
                fun pos(x: String) = AllLetters.indexOf(x).let { if (it < 0) AllLetters.lastIndex else it }
                val target = have.filter { pos(it) >= pos(l) }.minByOrNull { pos(it) } ?: have.maxBy { pos(it) }
                var idx = (if (myName != null) 1 else 0)
                for ((k, v) in sections) { if (k == target) break; idx += 1 + v.size }
                scope.launch { listState.scrollToItem(idx) }
            }
        }
    }
}

@Composable
fun ContactRow(
    k: ContactSummary,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    select: Boolean? = null,
    onClick: () -> Unit,
) {
    val c = LocalIos.current
    Column(modifier.fillMaxWidth().tap(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().height(46.dp).padding(start = 16.dp, end = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            if (select != null) {
                SelectCircle(select)
                Spacer(Modifier.width(14.dp))
            }
            Avatar(k.name, k.photo, 32.dp)
            Spacer(Modifier.width(12.dp))
            Text(k.name, fontSize = 17.sp, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (k.starred) Icon(PhoneIcons.StarFill, null, tint = c.tertiary, modifier = Modifier.size(14.dp))
            trailing?.invoke()
        }
        Divider(60.dp)
    }
}

/** The A–Z strip on the right: tap or slide to jump. */
private val AllLetters = ('A'..'Z').map { it.toString() } + "#"

@Composable
private fun AlphabetIndex(letters: List<String>, modifier: Modifier, onLetter: (String) -> Unit) {
    var h by remember { mutableIntStateOf(1) }
    val ctx = LocalContext.current
    var current by remember { mutableStateOf<String?>(null) }
    var touchY by remember { mutableFloatStateOf(0f) }
    fun at(y: Float) {
        touchY = y.coerceIn(0f, h.toFloat())
        val l = letters[((y / h) * letters.size).toInt().coerceIn(0, letters.lastIndex)]
        if (l != current) { current = l; Haptics.scrub(ctx); onLetter(l) }
    }
    Box(modifier) {
        Column(
            Modifier.padding(end = 2.dp).onSizeChanged { h = it.height.coerceAtLeast(1) }
                // Answers the moment you touch it (no waiting for the finger to move), then follows the slide.
                .pointerInput(letters) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        at(down.position.y)
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull() ?: break
                            if (!ch.pressed) break
                            ch.consume()
                            at(ch.position.y)
                        }
                        current = null
                    }
                }
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach {
                Text(
                    it, fontSize = 11.sp, lineHeight = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    color = if (it == current) LocalIos.current.label else systemAccent(),
                )
            }
        }
        // The letter you're on, big, beside your finger.
        current?.let { l ->
            val d = androidx.compose.ui.platform.LocalDensity.current
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-44).dp, y = with(d) { touchY.toDp() } - 28.dp)
                    .size(56.dp).clip(CircleShape).background(LocalIos.current.card.copy(alpha = 0.96f)),
                contentAlignment = Alignment.Center,
            ) { Text(l, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = LocalIos.current.label) }
        }
    }
}

// ---------- Contact card ----------

@Composable
/**
 * A person's card: the same screen in Phone and in Contacts. [fromRecents] is the call you tapped ⓘ on
 * in Recents, which adds Delete from Recents at the bottom.
 */
fun ContactCard(id: Long, back: () -> Unit, fromRecents: com.phone.shatheitguy.data.RecentGroup? = null) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<ContactDetail?>(null) }
    var gone by remember { mutableStateOf(false) }
    var blockedNow by remember { mutableStateOf(false) }
    var pickNumber by remember { mutableStateOf<String?>(null) }
    var photoTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, store.contactsVersion, photoTick) {
        val r = withContext(Dispatchers.IO) { ContactsRepo.detail(ctx, id) }
        if (r == null) gone = true else d = r
        blockedNow = withContext(Dispatchers.IO) { r?.phones?.any { Blocked.isBlocked(ctx, it.value) } == true }
    }
    // The Contact Poster: a big picture at the top of the card (and behind the call screen in Phone).
    var posterTick by remember { mutableIntStateOf(0) }
    val poster by produceState(com.phone.shatheitguy.data.Posters.cached(id), id, store.contactsVersion, posterTick) {
        value = withContext(Dispatchers.IO) { com.phone.shatheitguy.data.Posters.load(ctx, id) }
    }
    var posterMenu by remember { mutableStateOf(false) }
    val pickPoster = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val raw = d?.editRawId
        if (uri != null && raw != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { com.phone.shatheitguy.data.Posters.save(ctx, id, raw, uri) }
            if (ok) posterTick++ else app.toast("Couldn't use this picture.")
        } else if (uri != null) app.toast("This contact can't be changed.")
    }
    if (gone) { LaunchedEffect(Unit) { back() }; return }
    val x = d ?: return
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val pb = poster
            if (pb != null) {
                // Like iPhone: the poster fills the top of the card, with the name over it.
                Box(Modifier.fillMaxWidth().height(440.dp)) {
                    androidx.compose.foundation.Image(
                        pb.asImageBitmap(), null, Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.Transparent,
                                0.6f to Color.Transparent, 1f to c.bg,
                            ),
                        ),
                    )
                    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (x.photo != null) {
                            Avatar(x.name, x.photo, 72.dp, Modifier.border(2.dp, Color.White, CircleShape))
                            Spacer(Modifier.height(8.dp))
                        }
                        Text(
                            x.name, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                            style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 12f)),
                        )
                        listOfNotNull(x.jobTitle, x.company).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                            Text(it, fontSize = 15.sp, color = Color.White.copy(alpha = 0.85f))
                        }
                    }
                }
            } else {
                Spacer(Modifier.statusBarsPadding().height(64.dp))
                Avatar(x.name, x.photo, 110.dp)
                Spacer(Modifier.height(12.dp))
                Text(x.name, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                listOfNotNull(x.jobTitle, x.company).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                    Text(it, fontSize = 15.sp, color = c.secondary)
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val first = x.phones.firstOrNull()?.value
                val mail = x.emails.firstOrNull()?.value
                QuickAction(PhoneIcons.Message, "message", first != null, Modifier.weight(1f)) { first?.let { sms(ctx, it) } }
                QuickAction(PhoneIcons.Handset, "call", first != null, Modifier.weight(1f)) {
                    if (x.phones.size > 1) pickNumber = "call" else first?.let { Dialer.call(ctx, it) }
                }
                QuickAction(PhoneIcons.Mail, "mail", mail != null, Modifier.weight(1f)) { mail?.let { email(ctx, it) } }
            }
            Spacer(Modifier.height(16.dp))
            // Recent calls with this person, newest first, like the iPhone card.
            val recent = remember(store.calls, x.phones) {
                if (x.phones.isEmpty()) emptyList()
                else store.calls.filter { e -> e.number.isNotBlank() && x.phones.any { Numbers.same(it.value, e.number) } }.take(5)
            }
            if (recent.isNotEmpty()) {
                GroupCard {
                    Text("Recent Calls", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp))
                    recent.forEach { call ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.width(110.dp)) {
                                Text(Fmt.day(call.date), fontSize = 13.sp, color = c.secondary)
                                Text(Fmt.time(call.date), fontSize = 15.sp, color = c.label)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(kind(call), fontSize = 15.sp, color = if (call.missed) c.red else c.label)
                                Recents.duration(call.duration).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 13.sp, color = c.secondary) }
                            }
                            RecordingBadge(call)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
            if (x.phones.isNotEmpty()) {
                GroupCard {
                    x.phones.forEachIndexed { i, p ->
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            LabeledRow(p.label, Dialer.format(ctx, p.value), systemAccent(), last = i == x.phones.lastIndex, onLongClick = { menu = true }) {
                                Dialer.call(ctx, p.value)
                            }
                            IosMenu(menu, { menu = false }, numberMenu(ctx, p.value))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if (x.emails.isNotEmpty() || x.addresses.isNotEmpty() || x.birthday != null) {
                GroupCard {
                    val rows = ArrayList<@Composable (Boolean) -> Unit>()
                    x.emails.forEach { e -> rows += { last -> LabeledRow(e.label, e.value, systemAccent(), last) { email(ctx, e.value) } } }
                    x.addresses.forEach { a -> rows += { last -> LabeledRow(a.label, a.value, last = last) { map(ctx, a.value) } } }
                    x.birthday?.let { b -> rows += { last -> LabeledRow("birthday", birthdayText(b), last = last) } }
                    rows.forEachIndexed { i, r -> r(i == rows.lastIndex) }
                }
                Spacer(Modifier.height(16.dp))
            }
            // Like iPhone: the actions in one card, the poster in its own, Block on its own in red.
            GroupCard {
                if (x.phones.isNotEmpty()) SimpleRow("Send Message", systemAccent()) { if (x.phones.size > 1) pickNumber = "sms" else sms(ctx, x.phones[0].value) }
                SimpleRow("Share Contact", systemAccent()) { share(ctx, x) }
                SimpleRow(if (x.starred) "Remove from Favorites" else "Add to Favorites", systemAccent(), last = true) {
                    scope.launch {
                        withContext(Dispatchers.IO) { ContactsRepo.setStarred(ctx, x.id, !x.starred) }
                        store.reloadContacts()
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            GroupCard {
                Box {
                    SimpleRow(if (poster != null) "Change Contact Poster" else "Add Contact Poster", systemAccent(), last = true) {
                        if (poster != null) posterMenu = true
                        else pickPoster.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    IosMenu(posterMenu, { posterMenu = false }, listOf(
                        MenuAction("Choose Photo", IosIcons.Photo) {
                            pickPoster.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        MenuAction("Remove Poster", IosIcons.Trash, destructive = true) {
                            scope.launch { withContext(Dispatchers.IO) { com.phone.shatheitguy.data.Posters.remove(ctx, id) }; posterTick++ }
                        },
                    ))
                }
            }
            if (x.phones.isNotEmpty() && Blocked.supported(ctx)) {
                Spacer(Modifier.height(16.dp))
                GroupCard {
                    SimpleRow(if (blockedNow) "Unblock this Caller" else "Block this Caller", c.red, last = true) {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                x.phones.forEach { if (blockedNow) Blocked.unblock(ctx, it.value) else Blocked.block(ctx, it.value) }
                            }
                            blockedNow = !blockedNow
                            app.toast(if (blockedNow) "Calls from ${x.name} will be blocked" else "${x.name} is unblocked")
                        }
                    }
                }
            }
            if (fromRecents != null) {
                Spacer(Modifier.height(16.dp))
                GroupCard {
                    SimpleRow("Delete from Recents", c.red, last = true) {
                        scope.launch {
                            withContext(Dispatchers.IO) { com.phone.shatheitguy.data.CallLogRepo.delete(ctx, fromRecents.calls.map { it.id }) }
                            store.reloadCalls(); back()
                        }
                    }
                }
            }
            if (x.accounts.isNotEmpty()) {
                Text(
                    "Saved in " + x.accounts.joinToString(", ") { if (it.type == "com.google") "Google (${it.name})" else it.label },
                    fontSize = 13.sp, color = c.secondary, modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
        }
        TopBar(back) { GlassPill("Edit") { app.push(Route.EditContact(id)) } }
    }
    pickNumber?.let { what ->
        ActionSheet(null, x.phones.map { p ->
            MenuAction("${p.label}  ${Dialer.format(ctx, p.value)}", null) { if (what == "call") Dialer.call(ctx, p.value) else sms(ctx, p.value) }
        }) { pickNumber = null }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = LocalIos.current
    val col = if (enabled) systemAccent() else c.tertiary
    Column(
        modifier.height(62.dp).clip(RoundedCornerShape(12.dp)).background(if (c.dark) c.card else Color.White).tap(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = col, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = col)
    }
}

@Composable
fun SimpleRow(title: String, color: Color, last: Boolean = false, onClick: () -> Unit) {
    Column {
        Text(title, fontSize = 17.sp, color = color, modifier = Modifier.fillMaxWidth().tap(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp))
        if (!last) Divider()
    }
}

fun numberMenu(ctx: Context, number: String): List<MenuAction> = listOf(
    MenuAction("Call", PhoneIcons.Handset) { Dialer.call(ctx, number) },
    MenuAction("Message", PhoneIcons.Message) { sms(ctx, number) },
    MenuAction("Copy", IosIcons.Copy) {
        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Number", number))
    },
)

fun sms(ctx: Context, number: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))) }
        .onFailure { android.widget.Toast.makeText(ctx, "No messaging app found.", android.widget.Toast.LENGTH_SHORT).show() }
}

private fun email(ctx: Context, to: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", to, null))) }
}

private fun map(ctx: Context, address: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address)))) }
}

private fun share(ctx: Context, d: ContactDetail) {
    val f = ContactsRepo.vcard(ctx, d.lookupKey, d.name) ?: return
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", f)
    val send = Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(send, "Share Contact")) }
}

/** "1990-05-14" → "14 May 1990"; "--05-14" (no year) → "14 May". */
fun birthdayText(raw: String): String {
    val m = Regex("^(\\d{4}|-)-?(\\d{2})-(\\d{2})").find(raw.trim()) ?: return raw
    val (y, mo, d) = m.destructured
    val months = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    val month = months.getOrNull(mo.toInt() - 1) ?: return raw
    return "${d.toInt()} $month" + if (y.length == 4) " $y" else ""
}

// ---------- Editor ----------

@Composable
fun EditContactScreen(id: Long?, addNumber: String?, back: () -> Unit) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(id == null) }
    var rawId by remember { mutableStateOf<Long?>(null) }
    var lookup by remember { mutableStateOf("") }
    var given by remember { mutableStateOf("") }
    var family by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var birthday by remember { mutableStateOf("") }
    val phones = remember { mutableStateListOf<Labeled>() }
    val emails = remember { mutableStateListOf<Labeled>() }
    val addresses = remember { mutableStateListOf<Labeled>() }
    val accounts = remember { ContactsRepo.writableAccounts(ctx) }
    var account by remember { mutableStateOf(accounts.firstOrNull { it.type == "com.google" } ?: accounts.first()) }
    var accountMenu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // The profile picture, like iPhone: Add Photo / Edit under it, applied when you tap Done.
    var photo by remember { mutableStateOf<String?>(null) }
    var newPhoto by remember { mutableStateOf<android.net.Uri?>(null) }
    var dropPhoto by remember { mutableStateOf(false) }
    var photoMenu by remember { mutableStateOf(false) }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) { newPhoto = uri; dropPhoto = false } }
    fun choosePhoto() = pickPhoto.launch(
        androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly),
    )
    val shownPhoto = newPhoto?.toString() ?: photo.takeUnless { dropPhoto }
    var ringtone by remember { mutableStateOf<String?>(null) }
    var ringtoneChanged by remember { mutableStateOf(false) }
    val ringtoneName by produceState("Default", ringtone) {
        val r = ringtone
        value = if (r == null) "Default" else withContext(Dispatchers.IO) {
            runCatching { android.media.RingtoneManager.getRingtone(ctx, android.net.Uri.parse(r))?.getTitle(ctx) }.getOrNull() ?: "Custom"
        }
    }
    val pickRingtone = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode != android.app.Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = res.data?.getParcelableExtra<android.net.Uri>(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val def = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE)
        ringtone = if (uri == null || uri == def || uri == android.provider.Settings.System.DEFAULT_RINGTONE_URI) null else uri.toString()
        ringtoneChanged = true
    }
    fun chooseRingtone() {
        val i = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_RINGTONE)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "Ringtone")
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, android.provider.Settings.System.DEFAULT_RINGTONE_URI)
            .putExtra(
                android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                ringtone?.let { android.net.Uri.parse(it) } ?: android.provider.Settings.System.DEFAULT_RINGTONE_URI,
            )
        runCatching { pickRingtone.launch(i) }.onFailure { app.toast("No ringtone picker on this phone.") }
    }

    LaunchedEffect(id) {
        if (id != null) {
            val d = withContext(Dispatchers.IO) { ContactsRepo.detail(ctx, id) }
            if (d != null) {
                rawId = d.editRawId
                photo = d.photo
                ringtone = withContext(Dispatchers.IO) { contactRingtone(ctx, id) }
                lookup = d.lookupKey
                given = d.given.ifEmpty { if (d.family.isEmpty()) d.name else "" }
                family = d.family
                company = d.company.orEmpty()
                birthday = d.birthday.orEmpty()
                phones += d.phones; emails += d.emails; addresses += d.addresses
            }
        }
        if (addNumber != null && phones.none { Numbers.same(it.value, addNumber) }) phones += Labeled(addNumber, "mobile", PhoneTypes[0].first)
        loaded = true
    }
    val canSave = loaded && !saving && (given.isNotBlank() || family.isNotBlank() || company.isNotBlank() || phones.any { it.value.isNotBlank() } || emails.any { it.value.isNotBlank() })

    Column(Modifier.fillMaxSize().background(if (c.dark) Color.Black else Color(0xFFF2F2F7))) {
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp).height(52.dp)) {
            if (id == null) Text("New Contact", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, modifier = Modifier.align(Alignment.Center))
            Box(Modifier.align(Alignment.CenterStart)) { GlassPill("Cancel", onClick = back) }
            Box(Modifier.align(Alignment.CenterEnd)) {
                GlassPill("Done", color = if (canSave) systemAccent() else null, enabled = canSave) {
                    saving = true
                    scope.launch {
                        val edit = ContactEdit(given, family, company, phones.toList(), emails.toList(), addresses.toList(), birthday)
                        val newId = withContext(Dispatchers.IO) { ContactsRepo.save(ctx, edit, if (id == null) null else rawId, account) }
                        if (newId != null && ringtoneChanged) withContext(Dispatchers.IO) { setContactRingtone(ctx, newId, ringtone) }
                        if (newId != null && (newPhoto != null || dropPhoto)) {
                            val pic = newPhoto
                            val ok = withContext(Dispatchers.IO) {
                                if (pic != null) {
                                    val raw = (if (id == null) null else rawId) ?: ContactsRepo.detail(ctx, newId)?.editRawId
                                    raw != null && com.phone.shatheitguy.data.Posters.setPhoto(ctx, raw, pic)
                                } else { com.phone.shatheitguy.data.Posters.removePhoto(ctx, newId); true }
                            }
                            if (!ok) app.toast("Couldn't use this picture.")
                            forgetPhotos()
                        }
                        saving = false
                        if (newId == null) { app.toast("Couldn't save the contact."); return@launch }
                        store.reloadContacts()
                        back()
                        if (id == null) app.push(Route.Contact(newId))
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val photoTap: () -> Unit = { if (shownPhoto != null) photoMenu = true else choosePhoto() }
            Avatar("$given $family".trim().ifEmpty { null }, shownPhoto, 110.dp, Modifier.tap(onClick = photoTap))
            Text(
                if (shownPhoto != null) "Edit" else "Add Photo", fontSize = 15.sp, color = systemAccent(),
                modifier = Modifier.padding(top = 8.dp).tap(onClick = photoTap),
            )
            Spacer(Modifier.height(16.dp))
            GroupCard {
                Field(given, { given = it }, "First name")
                Divider()
                Field(family, { family = it }, "Last name")
                Divider()
                Field(company, { company = it }, "Company")
            }
            Spacer(Modifier.height(20.dp))
            MultiField(phones, "phone", PhoneTypes, KeyboardType.Phone)
            Spacer(Modifier.height(20.dp))
            MultiField(emails, "email", EmailTypes, KeyboardType.Email)
            Spacer(Modifier.height(20.dp))
            GroupCard {
                Row(Modifier.fillMaxWidth().tap { chooseRingtone() }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Ringtone", fontSize = 17.sp, color = c.label, modifier = Modifier.width(110.dp))
                    Text(ringtoneName, fontSize = 17.sp, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Icon(IosIcons.ChevronRight, null, tint = c.tertiary, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            MultiField(addresses, "address", AddressTypes, KeyboardType.Text)
            Spacer(Modifier.height(20.dp))
            GroupCard {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("birthday", fontSize = 15.sp, color = c.label, modifier = Modifier.width(90.dp))
                    Box(Modifier.weight(1f).tap { pickDate(ctx, birthday) { birthday = it } }.padding(vertical = 14.dp)) {
                        Text(if (birthday.isBlank()) "Add birthday" else birthdayText(birthday), fontSize = 17.sp, color = if (birthday.isBlank()) c.secondary else c.label)
                    }
                    if (birthday.isNotBlank()) Icon(PhoneIcons.Close, null, tint = c.secondary, modifier = Modifier.size(18.dp).tap { birthday = "" })
                }
            }
            if (id == null && accounts.size > 1) {
                Spacer(Modifier.height(20.dp))
                GroupCard {
                    Box {
                        Row(Modifier.fillMaxWidth().tap { accountMenu = true }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Save to", fontSize = 17.sp, color = c.label, modifier = Modifier.weight(1f))
                            Text(account.label, fontSize = 17.sp, color = c.secondary, maxLines = 1)
                        }
                        IosMenu(accountMenu, { accountMenu = false }, accounts.map { a -> MenuAction(a.label, null, checked = a == account) { account = a } })
                    }
                }
            }
            if (id != null) {
                Spacer(Modifier.height(30.dp))
                GroupCard { SimpleRow("Delete Contact", c.red, last = true) { confirmDelete = true } }
            }
        }
    }
    if (photoMenu) {
        ActionSheet(null, listOf(
            MenuAction("Choose Photo", IosIcons.Photo) { choosePhoto() },
            MenuAction("Delete Photo", IosIcons.Trash, destructive = true) { newPhoto = null; dropPhoto = true },
        )) { photoMenu = false }
    }
    if (confirmDelete && id != null) {
        ConfirmDialog("Delete Contact?", "This contact will be deleted from all your accounts.", "Delete Contact", onDismiss = { confirmDelete = false }) {
            confirmDelete = false
            scope.launch {
                val ok = withContext(Dispatchers.IO) { ContactsRepo.delete(ctx, id, lookup) }
                if (!ok) { app.toast("Couldn't delete the contact."); return@launch }
                store.reloadContacts()
                // Close the editor and the card underneath it.
                val idx = app.stack.indexOfFirst { (it.route as? Route.Contact)?.id == id }
                if (idx >= 0) app.popTo(idx) else back()
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, type: KeyboardType = KeyboardType.Text, modifier: Modifier = Modifier) {
    val c = LocalIos.current
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp)) {
        if (value.isEmpty()) Text(placeholder, fontSize = 17.sp, color = c.secondary)
        BasicTextField(
            value, onChange, singleLine = type != KeyboardType.Text || placeholder != "address",
            textStyle = TextStyle(fontSize = 17.sp, color = c.label), cursorBrush = SolidColor(systemAccent()),
            keyboardOptions = KeyboardOptions(keyboardType = type), modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MultiField(items: MutableList<Labeled>, what: String, types: List<Pair<Int, String>>, kb: KeyboardType) {
    val c = LocalIos.current
    GroupCard {
        items.forEachIndexed { i, item ->
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape).background(c.red).tap { items.removeAt(i) },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(10.dp, 2.dp).background(Color.White)) }
                Spacer(Modifier.width(10.dp))
                Box {
                    Row(Modifier.width(92.dp).tap { menu = true }.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.label, fontSize = 15.sp, color = systemAccent(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                        Icon(IosIcons.ChevronRight, null, tint = c.tertiary, modifier = Modifier.size(12.dp))
                    }
                    IosMenu(menu, { menu = false }, types.map { (t, l) -> MenuAction(l, null, checked = t == item.type) { items[i] = item.copy(type = t, label = l, custom = null) } })
                }
                Field(item.value, { items[i] = item.copy(value = it) }, what, kb, Modifier.weight(1f))
            }
            Divider(44.dp)
        }
        Row(
            Modifier.fillMaxWidth().tap { items += Labeled("", types[0].second, types[0].first) }.padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(22.dp).clip(CircleShape).background(CallGreen), contentAlignment = Alignment.Center) {
                Icon(PhoneIcons.Plus, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text("add $what", fontSize = 17.sp, color = c.label)
        }
    }
}

private fun pickDate(ctx: Context, current: String, done: (String) -> Unit) {
    val cal = java.util.Calendar.getInstance()
    Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(current)?.destructured?.let { (y, m, d) -> cal.set(y.toInt(), m.toInt() - 1, d.toInt()) }
    android.app.DatePickerDialog(ctx, { _, y, m, d -> done("%04d-%02d-%02d".format(y, m + 1, d)) },
        cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
}

// ---------- Pick a contact ----------

@Composable
fun PickContactScreen(purpose: PickPurpose, back: () -> Unit) {
    val app = LocalApp.current
    val store = LocalStore.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val shown = remember(store.contacts, query) {
        searchContacts(store.contacts, query).filter { purpose !is PickPurpose.Favorite || (!it.starred && it.numbers.isNotEmpty()) }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(back, if (purpose is PickPurpose.Favorite) "Add Favorite" else "Choose Contact")
        SearchField(query, { query = it })
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(shown, key = { it.id }) { k ->
                ContactRow(k) {
                    when (purpose) {
                        PickPurpose.Favorite -> scope.launch {
                            withContext(Dispatchers.IO) { ContactsRepo.setStarred(ctx, k.id, true) }
                            store.reloadContacts()
                            back()
                        }
                        is PickPurpose.AddNumber -> {
                            app.pop()
                            app.push(Route.EditContact(k.id, purpose.number))
                        }
                    }
                }
            }
        }
    }
}


private fun shareFile(ctx: Context, f: java.io.File, title: String) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", f)
    val send = Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(Intent.createChooser(send, title)) }
}

/** The round iOS selection circle: empty, or filled with the accent colour and a tick. */
@Composable
fun SelectCircle(on: Boolean) {
    val c = LocalIos.current
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .background(if (on) systemAccent() else Color.Transparent)
            .border(1.5.dp, if (on) Color.Transparent else c.tertiary, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(IosIcons.Check, null, tint = Color.White, modifier = Modifier.size(15.dp)) }
}

/** "My Card" name from last time, so it doesn't pop in after the list. */
private var myNameCache: String? = null


/** The contact's own ringtone (a sound URI), or null for the phone's default. */
private fun contactRingtone(ctx: android.content.Context, contactId: Long): String? = runCatching {
    ctx.contentResolver.query(
        android.content.ContentUris.withAppendedId(android.provider.ContactsContract.Contacts.CONTENT_URI, contactId),
        arrayOf(android.provider.ContactsContract.Contacts.CUSTOM_RINGTONE), null, null, null,
    )?.use { if (it.moveToFirst()) it.getString(0)?.takeIf { s -> s.isNotBlank() } else null }
}.getOrNull()

/** Sets (or clears, with null) the contact's ringtone. The Phone app plays it when they call. */
private fun setContactRingtone(ctx: android.content.Context, contactId: Long, uri: String?) {
    runCatching {
        val v = android.content.ContentValues().apply { put(android.provider.ContactsContract.Contacts.CUSTOM_RINGTONE, uri) }
        ctx.contentResolver.update(
            android.content.ContentUris.withAppendedId(android.provider.ContactsContract.Contacts.CONTENT_URI, contactId), v, null, null,
        )
    }
}
