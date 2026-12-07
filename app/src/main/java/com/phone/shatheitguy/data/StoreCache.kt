package com.phone.shatheitguy.data

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * A copy of contacts and recent calls on disk, so the app shows them the moment it opens
 * instead of waiting for Android to read them again. The real data replaces it a moment later.
 */
internal object StoreCache {
    private const val Version = 1

    private fun file(ctx: Context, name: String) = File(ctx.noBackupFilesDir, "cache-$name.bin")

    private fun DataOutputStream.str(s: String?) { writeBoolean(s != null); if (s != null) writeUTF(s.take(16000)) }
    private fun DataInputStream.str(): String? = if (readBoolean()) readUTF() else null

    fun saveContacts(ctx: Context, list: List<ContactSummary>) = write(file(ctx, "contacts")) {
        writeInt(list.size)
        list.forEach { c ->
            writeLong(c.id); writeUTF(c.lookupKey); writeUTF(c.name); str(c.photo); writeBoolean(c.starred)
            writeInt(c.numbers.size); c.numbers.forEach { writeUTF(it) }
            writeInt(c.accounts.size); c.accounts.forEach { str(it.type); str(it.name) }
        }
    }

    fun loadContacts(ctx: Context): List<ContactSummary>? = read(file(ctx, "contacts")) {
        List(readInt()) {
            val id = readLong(); val key = readUTF(); val name = readUTF(); val photo = str(); val starred = readBoolean()
            val numbers = List(readInt()) { readUTF() }
            val accounts = List(readInt()) { Account(str(), str()) }.toSet()
            ContactSummary(id, key, name, photo, starred, numbers, accounts)
        }
    }

    fun saveCalls(ctx: Context, list: List<CallEntry>, missed: Int) = write(file(ctx, "calls")) {
        writeInt(missed)
        writeInt(list.size)
        list.forEach { e ->
            writeLong(e.id); writeUTF(e.number); str(e.name); writeInt(e.type); writeLong(e.date); writeLong(e.duration)
            str(e.account); str(e.label); str(e.photo)
        }
    }

    fun loadCalls(ctx: Context): Pair<List<CallEntry>, Int>? = read(file(ctx, "calls")) {
        val missed = readInt()
        List(readInt()) {
            CallEntry(
                id = readLong(), number = readUTF(), name = str(), type = readInt(), date = readLong(), duration = readLong(),
                account = str(), label = str(), photo = str(),
            )
        } to missed
    }

    fun clear(ctx: Context) { file(ctx, "contacts").delete(); file(ctx, "calls").delete() }

    private fun write(f: File, body: DataOutputStream.() -> Unit) {
        runCatching {
            val tmp = File(f.path + ".tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream(), 64 * 1024)).use { it.writeInt(Version); it.body() }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private fun <T> read(f: File, body: DataInputStream.() -> T): T? =
        if (!f.exists()) null else runCatching {
            DataInputStream(BufferedInputStream(f.inputStream(), 64 * 1024)).use { if (it.readInt() != Version) null else it.body() }
        }.getOrNull()
}
