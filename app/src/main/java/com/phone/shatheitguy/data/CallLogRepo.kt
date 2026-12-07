package com.phone.shatheitguy.data

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.CallLog.Calls

object CallLogRepo {
    fun load(ctx: Context, limit: Int = 1000): List<CallEntry> {
        val out = ArrayList<CallEntry>()
        val uri = Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, limit.toString()).build()
        runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    Calls._ID, Calls.NUMBER, Calls.CACHED_NAME, Calls.TYPE, Calls.DATE, Calls.DURATION,
                    Calls.PHONE_ACCOUNT_ID, Calls.CACHED_NUMBER_LABEL, Calls.CACHED_PHOTO_URI, Calls.NUMBER_PRESENTATION,
                ),
                null, null, "${Calls.DATE} DESC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val presentation = c.getInt(9)
                    val number = if (presentation == Calls.PRESENTATION_ALLOWED || presentation == 0) c.getString(1) ?: "" else ""
                    out += CallEntry(
                        id = c.getLong(0), number = number, name = c.getString(2)?.ifBlank { null },
                        type = c.getInt(3), date = c.getLong(4), duration = c.getLong(5),
                        account = c.getString(6), label = c.getString(7), photo = c.getString(8),
                    )
                }
            }
        }
        return out
    }

    fun delete(ctx: Context, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        runCatching {
            ids.chunked(400).forEach { chunk ->
                ctx.contentResolver.delete(Calls.CONTENT_URI, "${Calls._ID} IN (${chunk.joinToString(",")})", null)
            }
        }
    }

    fun clearAll(ctx: Context) { runCatching { ctx.contentResolver.delete(Calls.CONTENT_URI, null, null) } }

    /** Marks missed calls as seen, so the badge clears. */
    fun markMissedRead(ctx: Context) {
        runCatching {
            val v = ContentValues().apply { put(Calls.NEW, 0); put(Calls.IS_READ, 1) }
            ctx.contentResolver.update(Calls.CONTENT_URI, v, "${Calls.TYPE}=? AND (${Calls.NEW}=1 OR ${Calls.IS_READ}=0)", arrayOf(Calls.MISSED_TYPE.toString()))
        }
    }

    fun unseenMissed(ctx: Context): Int = runCatching {
        ctx.contentResolver.query(
            Calls.CONTENT_URI, arrayOf(Calls._ID), "${Calls.TYPE}=? AND ${Calls.NEW}=1 AND (${Calls.IS_READ}=0 OR ${Calls.IS_READ} IS NULL)",
            arrayOf(Calls.MISSED_TYPE.toString()), null,
        )?.use { it.count } ?: 0
    }.getOrDefault(0)

    /** The last number you called, for pressing Call on an empty keypad. */
    fun lastDialed(ctx: Context): String? = runCatching { Calls.getLastOutgoingCall(ctx)?.ifBlank { null } }.getOrNull()
}

/** Numbers the phone blocks. Only the default Phone app (or the system) may read and change this list. */
object Blocked {
    fun supported(ctx: Context) = runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(ctx) }.getOrDefault(false)

    fun list(ctx: Context): List<Pair<Long, String>> = runCatching {
        ctx.contentResolver.query(
            BlockedNumberContract.BlockedNumbers.CONTENT_URI,
            arrayOf(BlockedNumberContract.BlockedNumbers.COLUMN_ID, BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER),
            null, null, null,
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to (c.getString(1) ?: "")) } } ?: emptyList()
    }.getOrDefault(emptyList())

    fun isBlocked(ctx: Context, number: String) =
        number.isNotBlank() && runCatching { BlockedNumberContract.isBlocked(ctx, number) }.getOrDefault(false)

    /** Never blocks emergency numbers. */
    fun block(ctx: Context, number: String): Boolean {
        if (number.isBlank() || com.phone.shatheitguy.telecom.Dialer.isEmergency(ctx, number)) return false
        return runCatching {
            val v = ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
            ctx.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v) != null
        }.getOrDefault(false)
    }

    fun unblock(ctx: Context, number: String) { runCatching { BlockedNumberContract.unblock(ctx, number) } }
}
