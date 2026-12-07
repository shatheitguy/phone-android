package com.phone.shatheitguy.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.Names
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

val TabBarSpace = 96.dp
val CallGreen = Color(0xFF34C759)
val CallRed = Color(0xFFFF3B30)

fun Modifier.tap(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.combinedTap(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier = composed {
    combinedClickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = onClick,
        onLongClick = onLongClick,
    )
}

fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

object Fmt {
    /** Recents style: time today, "Yesterday", the weekday this week, otherwise a short date. */
    fun recent(ms: Long): String {
        val now = Calendar.getInstance()
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        val days = daysBetween(c, now)
        return when {
            days == 0 -> time(ms)
            days == 1 -> "Yesterday"
            days in 2..6 -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(ms))
            else -> SimpleDateFormat("d/M/yy", Locale.getDefault()).format(Date(ms))
        }
    }

    fun time(ms: Long): String = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(ms))

    fun day(ms: Long): String {
        val now = Calendar.getInstance()
        val c = Calendar.getInstance().apply { timeInMillis = ms }
        return when (daysBetween(c, now)) {
            0 -> "Today"
            1 -> "Yesterday"
            else -> SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date(ms))
        }
    }

    private fun daysBetween(a: Calendar, b: Calendar): Int {
        val x = a.clone() as Calendar
        val y = b.clone() as Calendar
        for (cal in listOf(x, y)) {
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        }
        return ((y.timeInMillis - x.timeInMillis) / 86_400_000L).toInt()
    }
}

@Composable
fun glass(): Triple<Color, Color, Color> {
    val c = LocalIos.current
    return if (c.dark) Triple(Color(0xF22A2A2D), Color(0x26FFFFFF), Color.White)
    else Triple(Color(0xF8FFFFFF), Color(0x14000000), Color.Black)
}

@Composable
fun GlassCircle(icon: ImageVector, size: Dp = 46.dp, tint: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val (bg, border, fg) = glass()
    val col = tint ?: fg
    Box(
        Modifier.size(size).shadow(8.dp, CircleShape, clip = false).clip(CircleShape).background(bg)
            .border(0.5.dp, border, CircleShape).tap(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) col else col.copy(alpha = 0.3f), modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
fun GlassPill(text: String, color: Color? = null, enabled: Boolean = true, height: Dp = 46.dp, onClick: () -> Unit) {
    val (bg, border, fg) = glass()
    val col = color ?: fg
    Box(
        Modifier.height(height).shadow(8.dp, CircleShape, clip = false).clip(CircleShape).background(bg)
            .border(0.5.dp, border, CircleShape).tap(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) col else col.copy(alpha = 0.3f), fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * The floating glass tab bar, iOS 26 style, with the phone's accent colour behind the open tab.
 * Search is not part of the pill: like iOS it's its own round glass button on the right.
 */
@Composable
fun FloatingTabBar(allTabs: List<PhoneTab>, current: PhoneTab, missed: Int, onSelect: (PhoneTab) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalIos.current
    val (container, border, fg) = glass()
    val hasSearch = PhoneTab.Search in allTabs
    val tabs = allTabs - PhoneTab.Search
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val searchSize = 66.dp
    val itemW = ((screenW - 32.dp - 10.dp - if (hasSearch) searchSize + 12.dp else 0.dp) / tabs.size).coerceAtMost(76.dp)
    Row(
        modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.shadow(14.dp, CircleShape, clip = false).clip(CircleShape).background(container)
                .border(0.5.dp, border, CircleShape).blockTouches().padding(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SlidingTabs(
                count = tabs.size,
                selected = tabs.indexOf(current),
                itemWidth = itemW,
                itemHeight = 56.dp,
                highlight = systemAccent(),
                onSelect = { onSelect(tabs[it]) },
            ) { i, active ->
                val t = tabs[i]
                val col = if (active) Color.White else c.label
                Column(
                    Modifier.fillMaxSize().clip(CircleShape).tap { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box {
                        Icon(t.icon, null, tint = col, modifier = Modifier.size(25.dp))
                        if ((t == PhoneTab.Recents || t == PhoneTab.Calls) && missed > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp).clip(CircleShape).background(c.red)
                                    .padding(horizontal = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text(if (missed > 99) "99+" else "$missed", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(t.label, fontSize = 11.sp, lineHeight = 13.sp, color = col, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        if (hasSearch) {
            val on = current == PhoneTab.Search
            Box(
                Modifier.size(searchSize).shadow(14.dp, CircleShape, clip = false).clip(CircleShape)
                    .background(if (on) systemAccent() else container)
                    .border(0.5.dp, if (on) Color.Transparent else border, CircleShape)
                    .semantics { contentDescription = "Search"; selected = on }
                    .tap { onSelect(PhoneTab.Search) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(IosIcons.Search, null, tint = if (on) Color.White else fg, modifier = Modifier.size(27.dp))
            }
        }
    }
}

enum class PhoneTab(val label: String, val icon: ImageVector) {
    Calls("Calls", PhoneIcons.Handset),
    Search("Search", IosIcons.Search),
    Favorites("Favorites", PhoneIcons.StarFill),
    Recents("Recents", PhoneIcons.Recents),
    Contacts("Contacts", PhoneIcons.Contacts),
    Keypad("Keypad", PhoneIcons.Keypad),
    Voicemail("Voicemail", PhoneIcons.Voicemail),
}

/** A large iOS title with optional buttons on the right, above a screen's content. */
@Composable
fun LargeTitle(title: String, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = LocalIos.current
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            content = trailing,
        )
        Text(
            title, fontSize = 34.sp, fontWeight = FontWeight.Bold, color = c.label, letterSpacing = (-0.5).sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
        )
    }
}

/** A top bar with a back button and buttons on the right, for pushed screens. */
@Composable
fun TopBar(onBack: (() -> Unit)?, title: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = LocalIos.current
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp).height(52.dp)) {
        if (onBack != null) Box(Modifier.align(Alignment.CenterStart)) { GlassCircle(IosIcons.ChevronLeft, onClick = onBack) }
        if (title != null) {
            Text(
                title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp),
            )
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.dp), content = trailing)
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String = "Search", modifier: Modifier = Modifier) {
    val c = LocalIos.current
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).height(38.dp).clip(RoundedCornerShape(19.dp))
            .background(if (c.dark) Color(0xFF1C1C1E) else Color(0xFFEEEEF0)).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(IosIcons.Search, null, tint = c.secondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = c.secondary, fontSize = 17.sp)
            BasicTextField(
                value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 17.sp, color = c.label),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(systemAccent()),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(c.secondary).tap { onChange("") }, contentAlignment = Alignment.Center) {
                Icon(PhoneIcons.Close, null, tint = if (c.dark) Color.Black else Color.White, modifier = Modifier.size(11.dp))
            }
        }
    }
}

// ---------- Contact photos ----------

/** Contact photos, sized for the screen and kept by memory used (about 24 MB), so scrolling back doesn't reload them. */
private val photoCache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}
/** Photos that couldn't be opened, so they aren't tried again on every scroll. */
private val photoMissing = java.util.Collections.synchronizedSet(HashSet<String>())

/** A photo changed but kept its address: drop what's remembered so it's read again. */
fun forgetPhotos() { photoCache.evictAll(); photoMissing.clear() }

/** Reads a photo no bigger than [max] pixels across: big contact photos decode much faster that way. */
private fun decodePhoto(ctx: android.content.Context, uri: String, max: Int = 256): Bitmap? = runCatching {
    val u = Uri.parse(uri)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= max && bounds.outHeight / (sample * 2) >= max) sample *= 2
    ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
}.getOrNull()

/** Loads a contact photo from the contacts provider, cached. */
@Composable
fun rememberPhoto(uri: String?): Bitmap? {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf(uri?.let { photoCache.get(it) }) }
    LaunchedEffect(uri) {
        if (uri == null || bmp != null || uri in photoMissing) return@LaunchedEffect
        val b = withContext(Dispatchers.IO) { decodePhoto(ctx, uri) }
        if (b != null) { photoCache.put(uri, b); bmp = b } else photoMissing += uri
    }
    return bmp
}

private val avatarTop = Color(0xFFA5ABB8)
private val avatarBottom = Color(0xFF858A96)

/** The round contact picture: their photo, or initials on iOS grey, or a person glyph. */
@Composable
fun Avatar(name: String?, photo: String?, size: Dp, modifier: Modifier = Modifier) {
    val bmp = rememberPhoto(photo)
    val d = LocalDensity.current
    Box(
        modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(avatarTop, avatarBottom))),
        contentAlignment = Alignment.Center,
    ) {
        val initials = name?.let { Names.initials(it) }.orEmpty()
        when {
            bmp != null -> Image(bmp.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            initials.isNotEmpty() -> Text(
                initials, color = Color.White, fontWeight = FontWeight.Medium,
                fontSize = with(d) { (size * 0.4f).toSp() },
            )
            else -> Icon(PhoneIcons.Person, null, tint = Color.White, modifier = Modifier.size(size * 0.62f).offset(y = size * 0.08f))
        }
    }
}

// ---------- Grouped list ----------

@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalIos.current
    Column(
        modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (c.dark) c.card else Color.White),
        content = content,
    )
}

@Composable
fun Divider(start: Dp = 16.dp) {
    Box(Modifier.padding(start = start).fillMaxWidth().height(0.5.dp).background(LocalIos.current.separator))
}

/** A row in a contact card: small label above a tappable value. */
@Composable
fun LabeledRow(label: String, value: String, valueColor: Color? = null, last: Boolean = false, onLongClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null) {
    val c = LocalIos.current
    Column {
        Column(
            Modifier.fillMaxWidth().combinedTap({ onClick?.invoke() }, onLongClick).padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(label, fontSize = 14.sp, color = c.label)
            Text(value, fontSize = 17.sp, color = valueColor ?: c.label)
        }
        if (!last) Divider()
    }
}

// ---------- Menus and dialogs ----------

class MenuAction(
    val label: String,
    val icon: ImageVector?,
    val destructive: Boolean = false,
    val divider: Boolean = false,
    val checked: Boolean = false,
    val run: () -> Unit,
)

@Composable
fun IosMenu(expanded: Boolean, onDismiss: () -> Unit, actions: List<MenuAction>, spotlight: Boolean = false) {
    IosPopupMenu(expanded, onDismiss, actions.map { PopupItem(it.label, it.icon, it.destructive, it.divider, it.checked, it.run) }, spotlight)
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, destructive: Boolean = true, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = LocalIos.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (c.dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7),
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label) },
        text = { Text(message, fontSize = 14.sp, color = c.secondary) },
        confirmButton = {
            Text(
                confirm, color = if (destructive) c.red else c.label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tap(onClick = onConfirm).padding(10.dp),
            )
        },
        dismissButton = {
            Text("Cancel", color = c.label, fontSize = 17.sp, modifier = Modifier.tap(onClick = onDismiss).padding(10.dp))
        },
    )
}

@Composable
fun InputDialog(title: String, initial: String, confirm: String, phone: Boolean = false, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    val c = LocalIos.current
    var value by remember { mutableStateOf(initial) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(150); runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (c.dark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7),
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
        text = {
            BasicTextField(
                value, { value = it }, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 16.sp, color = c.label),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.label),
                keyboardOptions = KeyboardOptions(keyboardType = if (phone) KeyboardType.Phone else KeyboardType.Text),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).clip(RoundedCornerShape(8.dp))
                    .background(if (c.dark) Color(0xFF1C1C1E) else Color.White).padding(10.dp),
            )
        },
        confirmButton = {
            Text(
                confirm, color = if (value.isNotBlank()) c.label else c.tertiary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tap(enabled = value.isNotBlank()) { onConfirm(value.trim()) }.padding(10.dp),
            )
        },
        dismissButton = { Text("Cancel", color = c.label, fontSize = 17.sp, modifier = Modifier.tap(onClick = onDismiss).padding(10.dp)) },
    )
}

/** A bottom sheet of choices, like an iOS action sheet. */
@Composable
fun ActionSheet(title: String?, options: List<MenuAction>, onDismiss: () -> Unit) {
    val c = LocalIos.current
    BottomSheetDialog(onDismiss) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 8.dp).padding(bottom = 8.dp).blockTouches()) {
                val sheet = if (c.dark) Color(0xFF2C2C2E) else Color(0xFFF9F9F9)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(sheet)) {
                    if (title != null) {
                        Text(title, fontSize = 13.sp, color = c.secondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(14.dp))
                        Divider(0.dp)
                    }
                    options.forEachIndexed { i, o ->
                        if (i > 0) Divider(0.dp)
                        Row(
                            Modifier.fillMaxWidth().height(57.dp).clickable { onDismiss(); o.run() }.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            if (o.icon != null) { Icon(o.icon, null, tint = if (o.destructive) c.red else systemAccent(), modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                            Text(o.label, fontSize = 19.sp, color = if (o.destructive) c.red else systemAccent(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (o.checked) { Spacer(Modifier.width(8.dp)); Icon(IosIcons.Check, null, tint = systemAccent(), modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().height(57.dp).clip(RoundedCornerShape(14.dp)).background(sheet).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) { Text("Cancel", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = systemAccent()) }
            }
    }
}

/**
 * A dialog pinned to the bottom of the screen, sized to its content, like an iPhone action sheet.
 * Android doesn't always keep a dialog window off the navigation bar, so this measures where the
 * bar starts on the screen behind and lifts the sheet exactly above it. Tapping outside closes it.
 */
@Composable
fun BottomSheetDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val host = androidx.compose.ui.platform.LocalView.current.rootView
    val navBehind = WindowInsets.navigationBars.getBottom(density)
    androidx.compose.ui.window.Dialog(onDismiss, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        val view = androidx.compose.ui.platform.LocalView.current
        val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        SideEffect {
            window?.setGravity(android.view.Gravity.BOTTOM)
            window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        // Start lifted by the bar's height (never under it), then adjust to what's really needed.
        var lift by remember { mutableIntStateOf(navBehind) }
        Box(
            Modifier.fillMaxWidth()
                .onGloballyPositioned {
                    val h = IntArray(2).also { host.getLocationOnScreen(it) }
                    val navTop = h[1] + host.height - navBehind
                    val me = IntArray(2).also { view.getLocationOnScreen(it) }
                    val need = (me[1] + view.height - navTop).coerceAtLeast(0)
                    if (need != lift) lift = need
                }
                .padding(bottom = with(density) { lift.toDp() }),
            contentAlignment = Alignment.BottomCenter,
        ) { content() }
    }
}

// ---------- Pushed pages ----------

/** A screen that slides in from the right over the tabs, and slides out on back. */
@Composable
fun Page(onBack: () -> Unit, content: @Composable (back: () -> Unit) -> Unit) {
    val c = LocalIos.current
    val scope = rememberCoroutineScope()
    val w = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    val x = remember { Animatable(w) }
    LaunchedEffect(Unit) { x.animateTo(0f, tween(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    var leaving by remember { mutableStateOf(false) }
    val back: () -> Unit = {
        if (!leaving) {
            leaving = true
            scope.launch { x.animateTo(w, tween(260)); onBack() }
        }
    }
    BackHandler(onBack = back)
    Box(Modifier.fillMaxSize().graphicsLayer { translationX = x.value }.background(c.bg).blockTouchesBelow()) { content(back) }
}

/** Stops taps from reaching the screen underneath a page. */
private fun Modifier.blockTouchesBelow() = pointerInput(Unit) { detectTapGestures { } }

@Composable
fun EmptyState(title: String, message: String, action: String? = null, onAction: () -> Unit = {}) {
    val c = LocalIos.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.label, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(message, fontSize = 15.sp, color = c.secondary, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            Text(action, fontSize = 17.sp, color = systemAccent(), modifier = Modifier.tap(onClick = onAction).padding(8.dp))
        }
    }
}

/** The iOS 26 glass switch, like All / Missed in Recents: the chosen side sits in a darker pill. */
@Composable
fun GlassSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = LocalIos.current
    val (bg, border, fg) = glass()
    Row(
        Modifier.height(46.dp).shadow(8.dp, CircleShape, clip = false).clip(CircleShape).background(bg)
            .border(0.5.dp, border, CircleShape).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.fillMaxHeight().clip(CircleShape)
                    .background(if (on) (if (c.dark) Color(0xFF0B0B0C) else Color(0xFFE3E3E8)) else Color.Transparent)
                    .tap { onSelect(i) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(o, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1) }
        }
    }
}
