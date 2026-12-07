package com.phone.shatheitguy.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.data.CallLogRepo
import com.phone.shatheitguy.data.Numbers
import com.phone.shatheitguy.data.T9
import com.phone.shatheitguy.telecom.Dialer
import com.phone.shatheitguy.telecom.Line

private val Keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#")

/** The 3×4 keypad. [onPress] fires on touch, [onRelease] when let go (for DTMF tones). */
@Composable
fun DialPad(
    dark: Boolean,
    onPress: (Char) -> Unit,
    onRelease: () -> Unit = {},
    onLong: ((Char) -> Unit)? = null,
) {
    val c = LocalIos.current
    val view = LocalView.current
    val keyBg = if (dark) Color.White.copy(alpha = 0.16f) else if (c.dark) Color(0xFF333335) else Color(0xFFE5E5EA)
    val fg = if (dark) Color.White else c.label
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val key = minOf(80.dp, (maxWidth - 80.dp) / 3)
        Column(verticalArrangement = Arrangement.spacedBy(key * 0.18f)) {
            Keys.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(key * 0.34f)) {
                    row.forEach { k ->
                        val ch = k[0]
                        Box(
                            Modifier.size(key).clip(CircleShape).background(keyBg).pressRelease(
                                onPress = { view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onPress(ch) },
                                onRelease = onRelease,
                                onLong = onLong?.let { l -> { l(ch) } },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    k, color = fg, fontSize = if (ch == '*') 40.sp else 36.sp, lineHeight = 38.sp,
                                    modifier = if (ch == '*') Modifier.offset(y = 6.dp) else Modifier,
                                )
                                val letters = when (ch) { '0' -> "+"; '1' -> ""; else -> T9.lettersFor(ch) }
                                if (ch != '*' && ch != '#') {
                                    Text(letters.ifEmpty { " " }, color = fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, lineHeight = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Plays the keypad tones while a key is held, when the phone's "Dial pad tones" setting is on. */
private class Tones(ctx: android.content.Context) {
    private val on = runCatching { Settings.System.getInt(ctx.contentResolver, Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 1 }.getOrDefault(true)
    private val gen = if (on) runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() else null
    fun start(ch: Char) {
        val tone = when (ch) {
            in '0'..'9' -> ToneGenerator.TONE_DTMF_0 + (ch - '0')
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        gen?.startTone(tone, 150)
    }
    fun stop() = gen?.stopTone()
    fun release() = gen?.release()
}

@Composable
fun KeypadScreen() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val c = LocalIos.current
    val store = LocalStore.current
    val tones = remember { Tones(ctx) }
    DisposableEffect(Unit) { onDispose { tones.release() } }
    var number by app::dial
    val lines = remember { Dialer.lines(ctx) }
    val defaultLine = remember { Dialer.defaultLine(ctx) }
    var line by remember { mutableStateOf<PhoneAccountHandle?>(null) }
    var lineMenu by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var pasteMenu by remember { mutableStateOf(false) }
    // Where the next key goes, as an index into [number]. null = at the end (the usual case).
    // Set by tapping or dragging on the number, like a text field.
    var cursorAt by remember { mutableStateOf<Int?>(null) }
    val cursor = cursorAt?.coerceIn(0, number.length) ?: number.length
    fun setNumber(n: String) { number = n; cursorAt = null }
    fun insert(ch: Char) {
        number = number.substring(0, cursor) + ch + number.substring(cursor)
        if (cursorAt != null) cursorAt = cursor + 1
    }
    fun backspace() {
        if (cursor == 0) return
        number = number.removeRange(cursor - 1, cursor)
        if (cursorAt != null) cursorAt = cursor - 1
    }

    // The best contact for what's typed, by number or by the letters on the keys.
    val match = remember(number, store.contacts) {
        if (number.length < 2) null
        else {
            val digits = Numbers.digitsOnly(number).removePrefix("+")
            store.contacts.asSequence().mapNotNull { k ->
                val byNumber = k.numbers.firstOrNull { Numbers.digitsOnly(it).contains(digits) }
                when {
                    k.numbers.any { Numbers.same(it, number) } -> Triple(k, k.numbers.first { Numbers.same(it, number) }, 10)
                    byNumber != null -> Triple(k, byNumber, 4)
                    k.numbers.isNotEmpty() && T9.score(k.name, number) > 0 -> Triple(k, k.numbers.first(), T9.score(k.name, number))
                    else -> null
                }
            }.maxByOrNull { it.third }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = TabBarSpace)) {
        Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp)) {
            if (lines.size > 1) {
                val label = lines.firstOrNull { it.handle == (line ?: defaultLine) }?.label ?: "Ask Every Time"
                Box(Modifier.align(Alignment.Center)) {
                    Row(
                        Modifier.clip(CircleShape).background(c.fill).tap { lineMenu = true }.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(PhoneIcons.Sim, null, tint = systemAccent(), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label, fontSize = 15.sp, color = c.label)
                    }
                    IosMenu(lineMenu, { lineMenu = false }, lines.map { l: Line ->
                        MenuAction(l.label + (l.number?.let { " · ${Dialer.format(ctx, it)}" } ?: ""), PhoneIcons.Sim, checked = l.handle == (line ?: defaultLine)) { line = l.handle }
                    })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        // The number, with Paste / Copy on long press.
        Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.padding(horizontal = 24.dp)) {
                NumberField(
                    number, ctx, if (cursorAt != null) cursor else null,
                    onCursor = { cursorAt = it },
                    onLongPress = { pasteMenu = true },
                )
                val clip = ctx.getSystemService(ClipboardManager::class.java)
                IosMenu(pasteMenu, { pasteMenu = false }, buildList {
                    if (number.isNotEmpty()) add(MenuAction("Copy", IosIcons.Copy) { clip?.setPrimaryClip(ClipData.newPlainText("Number", number)) })
                    add(MenuAction("Paste", IosIcons.Copy) {
                        val t = clip?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                        val n = Numbers.normalize(t)
                        if (n.isNotEmpty()) setNumber(n) else app.toast("Nothing to paste")
                    })
                })
            }
        }
        Box(Modifier.fillMaxWidth().height(30.dp), contentAlignment = Alignment.Center) {
            val m = match
            if (m != null) {
                Text(
                    m.first.name + "  " + Dialer.format(ctx, m.second), fontSize = 16.sp, color = systemAccent(),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tap { setNumber(Numbers.normalize(m.second)) }.padding(horizontal = 24.dp),
                )
            } else if (number.isNotEmpty()) {
                Box {
                    Text("Add Number", fontSize = 16.sp, color = systemAccent(), modifier = Modifier.tap { addMenu = true })
                    IosMenu(addMenu, { addMenu = false }, listOf(
                        MenuAction("Create New Contact", PhoneIcons.PersonAdd) { app.push(Route.EditContact(null, number)) },
                        MenuAction("Add to Existing Contact", PhoneIcons.Person) { app.push(Route.PickContact(PickPurpose.AddNumber(number))) },
                    ))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        DialPad(
            dark = false,
            onPress = { ch -> insert(ch); tones.start(ch) },
            onRelease = { tones.stop() },
            onLong = { ch ->
                when (ch) {
                    // Hold 0 for +, like every phone.
                    // The 0 that was just typed sits right before the cursor.
                    '0' -> if (cursor > 0 && number[cursor - 1] == '0') {
                        number = number.substring(0, cursor - 1) + "+" + number.substring(cursor)
                    }
                    '1' -> if (number == "1") { setNumber(""); Dialer.callVoicemail(ctx, line) }
                }
            },
        )
        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(78.dp).clip(CircleShape).background(CallGreen).tap {
                    if (number.isEmpty()) {
                        // Like iPhone: Call on an empty keypad brings back the last number you dialed.
                        CallLogRepo.lastDialed(ctx)?.let { setNumber(Numbers.normalize(it)) }
                    } else {
                        Dialer.call(ctx, number, line)
                        setNumber("")
                    }
                },
                contentAlignment = Alignment.Center,
            ) { Icon(PhoneIcons.Handset, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
            if (number.isNotEmpty()) {
                Box(
                    Modifier.align(Alignment.CenterEnd).padding(end = 52.dp).size(56.dp)
                        .combinedTap({ backspace() }, { setNumber("") }),
                    contentAlignment = Alignment.Center,
                ) { Icon(PhoneIcons.Backspace, null, tint = c.tertiary, modifier = Modifier.size(28.dp)) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Characters of the number itself; everything else in the formatted text is spacing. */
private fun isNumberChar(ch: Char) = ch in '0'..'9' || ch == '+' || ch == '*' || ch == '#' || ch == ',' || ch == ';'

/**
 * The typed number, formatted, with a cursor you can place: tap a spot or drag along it, and the
 * keys type there. [cursor] is an index into [number], or null for no cursor (typing at the end).
 */
@Composable
private fun NumberField(number: String, ctx: android.content.Context, cursor: Int?, onCursor: (Int) -> Unit, onLongPress: () -> Unit) {
    val c = LocalIos.current
    val accent = systemAccent()
    val formatted = if (number.isEmpty()) "" else Dialer.format(ctx, number)
    // Show the plain digits if formatting changed anything but spacing, so positions line up.
    val shown = if (formatted.filter(::isNumberChar) == number) formatted else number
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val latestCursor by rememberUpdatedState(onCursor)
    val latestLong by rememberUpdatedState(onLongPress)
    val latestShown by rememberUpdatedState(shown)

    // Number index <-> position in the shown text.
    fun toShown(i: Int): Int {
        var seen = 0
        shown.forEachIndexed { k, ch -> if (isNumberChar(ch)) { if (seen == i) return k; seen++ } }
        return shown.length
    }
    fun place(x: Float, y: Float) {
        val l = layout ?: return
        val offset = l.getOffsetForPosition(androidx.compose.ui.geometry.Offset(x, y))
        latestCursor(latestShown.take(offset).count(::isNumberChar))
    }

    val blink = androidx.compose.animation.core.rememberInfiniteTransition(label = "caret")
    val caretAlpha by blink.animateFloat(
        1f, 0f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.keyframes { durationMillis = 1000; 1f at 0; 1f at 499; 0f at 500; 0f at 999 },
        ),
        label = "caretAlpha",
    )
    Text(
        shown, fontSize = when { shown.length > 16 -> 28.sp; shown.length > 12 -> 34.sp; else -> 40.sp },
        color = c.label, maxLines = 1, overflow = TextOverflow.Clip, textAlign = TextAlign.Center,
        onTextLayout = { layout = it },
        modifier = Modifier.fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { o -> if (latestShown.isNotEmpty()) place(o.x, o.y) },
                    onLongPress = { latestLong() },
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    if (latestShown.isNotEmpty()) { change.consume(); place(change.position.x, change.position.y) }
                }
            }
            .drawWithContent {
                drawContent()
                val l = layout
                if (cursor != null && l != null && shown.isNotEmpty()) {
                    val r = l.getCursorRect(toShown(cursor).coerceIn(0, shown.length))
                    drawRect(
                        accent.copy(alpha = caretAlpha),
                        topLeft = androidx.compose.ui.geometry.Offset(r.left - 1.dp.toPx(), r.top + 4.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(2.dp.toPx(), r.height - 8.dp.toPx()),
                    )
                }
            },
    )
}
