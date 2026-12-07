package com.phone.shatheitguy.ui

import android.app.KeyguardManager
import android.content.Context
import android.telecom.Call
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phone.shatheitguy.telecom.Calls
import com.phone.shatheitguy.telecom.Dialer
import com.phone.shatheitguy.telecom.displayName
import com.phone.shatheitguy.telecom.startCallScreen
import com.phone.shatheitguy.telecom.stateOf
import kotlinx.coroutines.delay

/**
 * Calls in the camera island, like iPhone: an incoming call drops down as a card with Decline and
 * Accept while you're using the phone; during a call a pill keeps the timer. Tap to go back to the
 * call, long-press for Mute and End.
 */
object CallIsland {
    private const val Key = "call"
    /** The full call screen is in front; the island steps aside. */
    var screenVisible = false
    /** The incoming call is showing in the island, so its notification stays quiet. */
    var ringingInIsland = false
        private set

    fun update(ctx: Context) {
        val ringing = Calls.ringing
        val primary = Calls.primary
        val locked = ctx.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        ringingInIsland = false
        when {
            screenVisible || primary == null && ringing == null -> Island.hide(Key)
            ringing != null -> ringingInIsland = !locked && Island.show(ctx, incoming(ctx, ringing))
            locked -> Island.hide(Key)
            else -> Island.show(ctx, ongoing(ctx, primary!!))
        }
    }

    private fun incoming(ctx: Context, call: Call) = IslandSpec(
        Key, left = {}, right = {}, open = true,
        card = { _ ->
            val caller = Calls.caller(call)
            Row(
                Modifier.fillMaxWidth().tap { startCallScreen(ctx) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(caller?.name, caller?.photo, 46.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        listOfNotNull(caller?.label, Dialer.lineLabel(ctx, call.details.accountHandle?.id)).joinToString(" · ").ifBlank { "Incoming call" },
                        color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(call.displayName(ctx), color = Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                IslandButton(PhoneIcons.HangUp, CallRed, 48.dp) { Calls.end(call) }
                Spacer(Modifier.width(12.dp))
                IslandButton(PhoneIcons.Handset, CallGreen, 48.dp) { Calls.answer(call) }
            }
        },
    )

    private fun ongoing(ctx: Context, call: Call) = IslandSpec(
        Key,
        onTap = { startCallScreen(ctx) },
        left = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(PhoneIcons.Handset, null, tint = CallGreen, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                IslandText(callTime(call), CallGreen)
            }
        },
        right = {
            val st = call.stateOf()
            when {
                st == Call.STATE_HOLDING -> IslandText("Hold", Color(0xFFFF9F0A))
                Calls.audio?.isMuted == true -> Icon(PhoneIcons.MicOff, null, tint = CallRed, modifier = Modifier.size(16.dp))
                else -> IslandWave(CallGreen)
            }
        },
        card = { close ->
            val caller = Calls.caller(call)
            val muted = Calls.audio?.isMuted == true
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).tap { close(); startCallScreen(ctx) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(caller?.name, caller?.photo, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(call.displayName(ctx), color = Color.White, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(callTime(call), color = CallGreen, fontSize = 14.sp)
                    }
                }
                IslandButton(PhoneIcons.MicOff, if (muted) Color.White else Color(0xFF3A3A3C), 48.dp, if (muted) Color.Black else Color.White) {
                    Calls.service?.mute(!muted)
                }
                Spacer(Modifier.width(12.dp))
                IslandButton(PhoneIcons.HangUp, CallRed, 48.dp) { close(); Calls.end(call) }
            }
        },
    )

    @Composable
    private fun callTime(call: Call): String {
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(call) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
        Calls.version
        val start = call.details.connectTimeMillis
        if (call.stateOf() != Call.STATE_ACTIVE && call.stateOf() != Call.STATE_HOLDING || start <= 0) return "Calling"
        val s = ((now - start) / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }
}

@Composable
private fun IslandButton(icon: ImageVector, bg: Color, size: Dp, fg: Color = Color.White, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).background(bg).tap(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(size * 0.46f))
    }
}
