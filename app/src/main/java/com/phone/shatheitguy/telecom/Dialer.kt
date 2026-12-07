package com.phone.shatheitguy.telecom

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import android.widget.Toast
import com.phone.shatheitguy.data.Numbers
import java.util.Locale

/** A SIM or other calling account. */
data class Line(val handle: PhoneAccountHandle, val label: String, val number: String?, val color: Int)

/** Placing calls and the default-Phone-app role. */
object Dialer {
    private fun telecom(ctx: Context) = ctx.getSystemService(TelecomManager::class.java)
    private fun telephony(ctx: Context) = ctx.getSystemService(TelephonyManager::class.java)

    fun isDefault(ctx: Context): Boolean =
        ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    fun roleIntent(ctx: Context): Intent? = ctx.getSystemService(RoleManager::class.java)
        ?.takeIf { it.isRoleAvailable(RoleManager.ROLE_DIALER) }
        ?.createRequestRoleIntent(RoleManager.ROLE_DIALER)

    fun isEmergency(ctx: Context, number: String): Boolean {
        val n = Numbers.normalize(number)
        if (n.isEmpty()) return false
        return runCatching { telephony(ctx)?.isEmergencyNumber(n) == true }.getOrElse {
            @Suppress("DEPRECATION")
            runCatching { PhoneNumberUtils.isEmergencyNumber(n) }.getOrDefault(false)
        }
    }

    /** The SIMs and calling accounts that can place calls. */
    fun lines(ctx: Context): List<Line> {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return emptyList()
        val tm = telecom(ctx) ?: return emptyList()
        return runCatching {
            tm.callCapablePhoneAccounts.mapNotNull { h ->
                val a = tm.getPhoneAccount(h) ?: return@mapNotNull null
                Line(h, a.label?.toString()?.ifBlank { null } ?: "SIM", a.address?.schemeSpecificPart?.ifBlank { null }, a.highlightColor)
            }
        }.getOrDefault(emptyList())
    }

    /** The SIM the phone uses without asking, if one is set. */
    fun defaultLine(ctx: Context): PhoneAccountHandle? = runCatching {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) null
        else telecom(ctx)?.getDefaultOutgoingPhoneAccount(PhoneAccount.SCHEME_TEL)
    }.getOrNull()

    fun lineLabel(ctx: Context, accountId: String?): String? {
        if (accountId == null) return null
        val all = lines(ctx)
        if (all.size < 2) return null
        return all.firstOrNull { it.handle.id == accountId }?.label
    }

    /**
     * Calls [number]. Emergency numbers always go straight through Telecom, with no SIM question
     * and no checks that could stop them.
     */
    fun call(ctx: Context, number: String, line: PhoneAccountHandle? = null) {
        val n = Numbers.normalize(number)
        if (!Numbers.dialable(n) && !n.startsWith("*") && !n.startsWith("#")) {
            Toast.makeText(ctx, "Enter a number to call.", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = Uri.fromParts(PhoneAccount.SCHEME_TEL, n, null)
        if (isEmergency(ctx, n)) { placeEmergency(ctx, uri); return }
        val extras = Bundle()
        if (line != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line)
        place(ctx, uri, extras)
    }

    fun callVoicemail(ctx: Context, line: PhoneAccountHandle? = null) {
        val extras = Bundle()
        if (line != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line)
        place(ctx, Uri.fromParts(PhoneAccount.SCHEME_VOICEMAIL, "", null), extras)
    }

    fun voicemailNumber(ctx: Context): String? = runCatching {
        if (ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) null
        else telephony(ctx)?.voiceMailNumber?.ifBlank { null }
    }.getOrNull()

    private fun place(ctx: Context, uri: Uri, extras: Bundle) {
        val r = runCatching { telecom(ctx)!!.placeCall(uri, extras) }
        if (r.isFailure) {
            // Without the role or the permission Telecom refuses; hand the call to the system's own call screen instead.
            val ok = runCatching { ctx.startActivity(systemCall(uri)) }.isSuccess
            if (!ok) Toast.makeText(ctx, "Couldn't place the call. Allow Phone access or make this the default Phone app.", Toast.LENGTH_LONG).show()
        }
    }

    private fun placeEmergency(ctx: Context, uri: Uri) {
        val r = runCatching { telecom(ctx)!!.placeCall(uri, Bundle()) }
        if (r.isFailure) {
            runCatching { ctx.startActivity(systemCall(uri)) }.onFailure {
                // Last resort: the system's emergency dialer.
                runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, uri).setPackage("com.android.phone").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }

    private fun systemCall(uri: Uri) = Intent(Intent.ACTION_CALL, uri).setPackage("com.android.server.telecom").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun countryIso(ctx: Context): String = runCatching {
        val t = telephony(ctx)
        (t?.networkCountryIso?.ifBlank { null } ?: t?.simCountryIso?.ifBlank { null } ?: Locale.getDefault().country).uppercase()
    }.getOrDefault(Locale.getDefault().country.uppercase())

    @Volatile private var iso: String? = null

    /** Formats a number the way people write it in this country, e.g. "050 123 4567". */
    fun format(ctx: Context, raw: String): String {
        if (raw.isBlank()) return raw
        val n = Numbers.normalize(raw)
        if (n.isEmpty() || n.any { it == '*' || it == '#' || it == ',' || it == ';' }) return raw.trim()
        val country = iso ?: countryIso(ctx).also { iso = it }
        return runCatching { PhoneNumberUtils.formatNumber(n, country) }.getOrNull()?.ifBlank { null } ?: Numbers.group(n)
    }
}
