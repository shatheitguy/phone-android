package com.phone.shatheitguy.data

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import java.io.File

data class Account(val type: String?, val name: String?) {
    val label: String
        get() = when {
            type == null && name == null -> "Phone"
            type == "com.google" -> name ?: "Google"
            else -> name ?: type ?: "Other"
        }
    val local get() = type == null && name == null
}

data class ContactSummary(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photo: String?,
    val starred: Boolean,
    val numbers: List<String>,
    val accounts: Set<Account>,
)

data class Labeled(val value: String, val label: String, val type: Int = 0, val custom: String? = null)

data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photo: String?,
    val starred: Boolean,
    val phones: List<Labeled>,
    val emails: List<Labeled>,
    val addresses: List<Labeled>,
    val birthday: String?,
    val company: String?,
    val jobTitle: String?,
    val accounts: List<Account>,
    /** The raw contact we edit: a Google or phone one when there is one, so app-owned copies stay untouched. */
    val editRawId: Long?,
    val given: String,
    val family: String,
)

/** What the editor saves. */
data class ContactEdit(
    val given: String = "",
    val family: String = "",
    val company: String = "",
    val phones: List<Labeled> = emptyList(),
    val emails: List<Labeled> = emptyList(),
    val addresses: List<Labeled> = emptyList(),
    val birthday: String = "",
)

object ContactsRepo {
    fun loadAll(ctx: Context, alternativeSort: Boolean): List<ContactSummary> {
        val cr = ctx.contentResolver
        val numbers = HashMap<Long, MutableList<String>>()
        cr.query(Phone.CONTENT_URI, arrayOf(Phone.CONTACT_ID, Phone.NUMBER), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(1) ?: continue
                val list = numbers.getOrPut(c.getLong(0)) { ArrayList(2) }
                if (list.none { Numbers.same(it, n) }) list += n
            }
        }
        val accounts = HashMap<Long, MutableSet<Account>>()
        cr.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            "${RawContacts.DELETED}=0", null, null,
        )?.use { c ->
            while (c.moveToNext()) accounts.getOrPut(c.getLong(0)) { HashSet(2) } += Account(c.getString(1), c.getString(2))
        }
        val nameCol = if (alternativeSort) Contacts.DISPLAY_NAME_ALTERNATIVE else Contacts.DISPLAY_NAME_PRIMARY
        val out = ArrayList<ContactSummary>()
        cr.query(
            Contacts.CONTENT_URI,
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, nameCol, Contacts.PHOTO_THUMBNAIL_URI, Contacts.STARRED),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(2)?.takeIf { it.isNotBlank() } ?: numbers[id]?.firstOrNull() ?: continue
                out += ContactSummary(
                    id, c.getString(1) ?: "", name, c.getString(3), c.getInt(4) == 1,
                    numbers[id].orEmpty(), accounts[id].orEmpty(),
                )
            }
        }
        return out.sortedWith(compareBy(Names.order) { it.name })
    }

    fun detail(ctx: Context, id: Long): ContactDetail? {
        val cr = ctx.contentResolver
        var lookup = ""
        var name = ""
        var photo: String? = null
        var starred = false
        cr.query(
            ContentUris.withAppendedId(Contacts.CONTENT_URI, id),
            arrayOf(Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.PHOTO_URI, Contacts.STARRED), null, null, null,
        )?.use { c ->
            if (!c.moveToFirst()) return null
            lookup = c.getString(0) ?: ""
            name = c.getString(1) ?: ""
            photo = c.getString(2)
            starred = c.getInt(3) == 1
        } ?: return null

        val raws = ArrayList<Pair<Long, Account>>()
        cr.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(id.toString()), null,
        )?.use { c -> while (c.moveToNext()) raws += c.getLong(0) to Account(c.getString(1), c.getString(2)) }
        val editRaw = (raws.firstOrNull { it.second.type == "com.google" } ?: raws.firstOrNull { it.second.local }
            ?: raws.firstOrNull { !isAppAccount(it.second.type) } ?: raws.firstOrNull())?.first

        val phones = ArrayList<Labeled>()
        val emails = ArrayList<Labeled>()
        val addresses = ArrayList<Labeled>()
        var birthday: String? = null
        var company: String? = null
        var title: String? = null
        var given = ""
        var family = ""
        cr.query(
            Data.CONTENT_URI,
            arrayOf(Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.RAW_CONTACT_ID, Data.DATA5),
            "${Data.CONTACT_ID}=?", arrayOf(id.toString()), "${Data.IS_SUPER_PRIMARY} DESC, ${Data.IS_PRIMARY} DESC",
        )?.use { c ->
            while (c.moveToNext()) {
                val d1 = c.getString(1) ?: ""
                val type = c.getInt(2)
                val custom = c.getString(3)
                when (c.getString(0)) {
                    Phone.CONTENT_ITEM_TYPE -> if (d1.isNotBlank() && phones.none { Numbers.same(it.value, d1) }) {
                        phones += Labeled(d1, Phone.getTypeLabel(ctx.resources, type, custom).toString().lowercase(), type, custom)
                    }
                    Email.CONTENT_ITEM_TYPE -> if (d1.isNotBlank() && emails.none { it.value.equals(d1, true) }) {
                        emails += Labeled(d1, Email.getTypeLabel(ctx.resources, type, custom).toString().lowercase(), type, custom)
                    }
                    StructuredPostal.CONTENT_ITEM_TYPE -> if (d1.isNotBlank() && addresses.none { it.value == d1 }) {
                        addresses += Labeled(d1, StructuredPostal.getTypeLabel(ctx.resources, type, custom).toString().lowercase(), type, custom)
                    }
                    Event.CONTENT_ITEM_TYPE -> if (type == Event.TYPE_BIRTHDAY && birthday == null) birthday = d1
                    Organization.CONTENT_ITEM_TYPE -> if (company == null) { company = d1.ifBlank { null }; title = c.getString(4)?.ifBlank { null } }
                    StructuredName.CONTENT_ITEM_TYPE -> if (c.getLong(5) == editRaw || given.isEmpty() && family.isEmpty()) {
                        given = c.getString(2) ?: ""
                        family = c.getString(3) ?: ""
                    }
                }
            }
        }
        return ContactDetail(
            id, lookup, name, photo, starred, phones, emails, addresses, birthday, company, title,
            raws.map { it.second }.distinct(), editRaw, given, family,
        )
    }

    /** Messaging apps keep their own read-only copies (WhatsApp, Signal, Telegram…). */
    private fun isAppAccount(type: String?) = type != null && type != "com.google" &&
        (type.startsWith("com.whatsapp") || type.contains("signal") || type.contains("telegram") || type.contains("viber"))

    data class Found(val id: Long, val name: String, val photo: String?, val label: String?)

    /** The contact for a phone number, if any. */
    fun lookup(ctx: Context, number: String): Found? {
        if (number.isBlank()) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            ctx.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.DISPLAY_NAME,
                    ContactsContract.PhoneLookup.PHOTO_URI, ContactsContract.PhoneLookup.TYPE, ContactsContract.PhoneLookup.LABEL,
                ),
                null, null, null,
            )?.use { c ->
                if (!c.moveToFirst()) null
                else Found(
                    c.getLong(0), c.getString(1) ?: number, c.getString(2),
                    Phone.getTypeLabel(ctx.resources, c.getInt(3), c.getString(4)).toString().lowercase(),
                )
            }
        }.getOrNull()
    }

    fun setStarred(ctx: Context, id: Long, starred: Boolean) {
        val v = android.content.ContentValues().apply { put(Contacts.STARRED, if (starred) 1 else 0) }
        runCatching { ctx.contentResolver.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, id), v, null, null) }
    }

    fun delete(ctx: Context, id: Long, lookupKey: String): Boolean = runCatching {
        ctx.contentResolver.delete(Contacts.getLookupUri(id, lookupKey), null, null) > 0
    }.getOrDefault(false)

    /** Accounts that can hold new contacts: the phone itself plus every account that already syncs contacts. */
    fun writableAccounts(ctx: Context): List<Account> {
        val found = LinkedHashSet<Account>()
        found += Account(null, null)
        runCatching {
            ctx.contentResolver.query(
                RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.DELETED}=0", null, null,
            )?.use { c -> while (c.moveToNext()) Account(c.getString(0), c.getString(1)).takeIf { !isAppAccount(it.type) }?.let { found += it } }
        }
        runCatching {
            android.accounts.AccountManager.get(ctx).getAccountsByType("com.google").forEach { found += Account(it.type, it.name) }
        }
        return found.toList()
    }

    /** Saves a new contact, or the edited one. Returns the contact id. */
    fun save(ctx: Context, edit: ContactEdit, existingRaw: Long?, account: Account): Long? {
        val ops = ArrayList<ContentProviderOperation>()
        val rawRef: Int
        if (existingRaw == null) {
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, account.type)
                .withValue(RawContacts.ACCOUNT_NAME, account.name)
                .build()
            rawRef = 0
        } else {
            rawRef = -1
            val managed = listOf(
                StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE,
                StructuredPostal.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE,
            )
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection(
                    "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE} IN (${managed.joinToString(",") { "?" }})",
                    arrayOf(existingRaw.toString()) + managed,
                ).build()
            ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
                .withSelection(
                    "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=? AND ${Event.TYPE}=?",
                    arrayOf(existingRaw.toString(), Event.CONTENT_ITEM_TYPE, Event.TYPE_BIRTHDAY.toString()),
                ).build()
        }
        fun row(mime: String): ContentProviderOperation.Builder {
            val b = ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, mime)
            return if (existingRaw == null) b.withValueBackReference(Data.RAW_CONTACT_ID, rawRef) else b.withValue(Data.RAW_CONTACT_ID, existingRaw)
        }
        if (edit.given.isNotBlank() || edit.family.isNotBlank()) {
            ops += row(StructuredName.CONTENT_ITEM_TYPE)
                .withValue(StructuredName.GIVEN_NAME, edit.given.trim())
                .withValue(StructuredName.FAMILY_NAME, edit.family.trim()).build()
        }
        if (edit.company.isNotBlank()) ops += row(Organization.CONTENT_ITEM_TYPE).withValue(Organization.COMPANY, edit.company.trim()).build()
        edit.phones.filter { it.value.isNotBlank() }.forEach {
            ops += row(Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER, it.value.trim()).withValue(Phone.TYPE, it.type)
                .withValue(Phone.LABEL, it.custom).build()
        }
        edit.emails.filter { it.value.isNotBlank() }.forEach {
            ops += row(Email.CONTENT_ITEM_TYPE).withValue(Email.ADDRESS, it.value.trim()).withValue(Email.TYPE, it.type)
                .withValue(Email.LABEL, it.custom).build()
        }
        edit.addresses.filter { it.value.isNotBlank() }.forEach {
            ops += row(StructuredPostal.CONTENT_ITEM_TYPE).withValue(StructuredPostal.FORMATTED_ADDRESS, it.value.trim())
                .withValue(StructuredPostal.TYPE, it.type).withValue(StructuredPostal.LABEL, it.custom).build()
        }
        if (edit.birthday.isNotBlank()) {
            ops += row(Event.CONTENT_ITEM_TYPE).withValue(Event.START_DATE, edit.birthday.trim()).withValue(Event.TYPE, Event.TYPE_BIRTHDAY).build()
        }
        val res = runCatching { ctx.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops) }.getOrNull() ?: return null
        val rawId = existingRaw ?: res.firstOrNull()?.uri?.let { ContentUris.parseId(it) } ?: return null
        return ctx.contentResolver.query(
            ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), arrayOf(RawContacts.CONTACT_ID), null, null, null,
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null }
    }

    /** Writes the contact as a .vcf file in the cache, ready to share. */
    fun vcard(ctx: Context, lookupKey: String, name: String): File? = runCatching {
        val uri = Uri.withAppendedPath(Contacts.CONTENT_VCARD_URI, lookupKey)
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "").trim().ifBlank { "Contact" }
        val f = File(dir, "$safe.vcf")
        ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { a -> a.createInputStream().use { i -> f.outputStream().use { i.copyTo(it) } } }
            ?: return null
        f
    }.getOrNull()

    /** Several contacts in one .vcf file, for sharing a selection. */
    fun vcards(ctx: Context, lookupKeys: List<String>): File? = runCatching {
        if (lookupKeys.isEmpty()) return null
        val uri = Uri.withAppendedPath(Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(lookupKeys.joinToString(":")))
        val dir = File(ctx.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "${lookupKeys.size} Contacts.vcf")
        ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { a -> a.createInputStream().use { i -> f.outputStream().use { i.copyTo(it) } } }
            ?: return null
        f
    }.getOrNull()

    /** The "My Card" profile name, if one is set up. */
    fun profileName(ctx: Context): String? = runCatching {
        ctx.contentResolver.query(ContactsContract.Profile.CONTENT_URI, arrayOf(Contacts.DISPLAY_NAME_PRIMARY), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()
}

/** Phone number types offered in the editor, in iOS order. */
val PhoneTypes = listOf(
    Phone.TYPE_MOBILE to "mobile", Phone.TYPE_HOME to "home", Phone.TYPE_WORK to "work",
    Phone.TYPE_MAIN to "main", Phone.TYPE_FAX_HOME to "home fax", Phone.TYPE_FAX_WORK to "work fax", Phone.TYPE_OTHER to "other",
)
val EmailTypes = listOf(Email.TYPE_HOME to "home", Email.TYPE_WORK to "work", Email.TYPE_OTHER to "other")
val AddressTypes = listOf(StructuredPostal.TYPE_HOME to "home", StructuredPostal.TYPE_WORK to "work", StructuredPostal.TYPE_OTHER to "other")
