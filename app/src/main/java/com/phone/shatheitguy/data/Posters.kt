package com.phone.shatheitguy.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.ContactsContract.Data
import android.util.LruCache
import java.io.ByteArrayOutputStream

/**
 * Contact Posters, like iPhone: a big picture for a person, shown on their contact card and behind
 * the call screen when they call. It's kept with the contact in the phone's own contacts, so Phone
 * and Contacts both see the same poster (it stays on this phone; accounts don't sync it).
 */
object Posters {
    const val Mime = "vnd.android.cursor.item/vnd.shatheitguy.poster"
    private const val W = 720
    private const val H = 1280

    private val cache = LruCache<Long, Bitmap>(6)

    fun cached(contactId: Long): Bitmap? = cache.get(contactId)

    /** Always reads the latest (it may have just changed in the other app); the cache only fills the first frame. */
    fun load(ctx: Context, contactId: Long): Bitmap? {
        val bytes = runCatching {
            ctx.contentResolver.query(
                Data.CONTENT_URI, arrayOf(Data.DATA15),
                "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(contactId.toString(), Mime), "${Data._ID} DESC",
            )?.use { c -> if (c.moveToFirst()) c.getBlob(0) else null }
        }.getOrNull()
        val bmp = bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
        if (bmp != null) cache.put(contactId, bmp) else cache.remove(contactId)
        return bmp
    }

    /** Makes [picture] this contact's poster: cut to a tall phone-screen shape and saved with the contact. */
    fun save(ctx: Context, contactId: Long, rawId: Long, picture: Uri): Boolean = runCatching {
        val bmp = fit(ctx, picture, W, H) ?: return false
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
        val cr = ctx.contentResolver
        cr.delete(Data.CONTENT_URI, "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(contactId.toString(), Mime))
        cr.insert(Data.CONTENT_URI, ContentValues().apply {
            put(Data.RAW_CONTACT_ID, rawId)
            put(Data.MIMETYPE, Mime)
            put(Data.DATA1, "poster")
            put(Data.DATA15, out.toByteArray())
        }) ?: return false
        cache.put(contactId, bmp)
        true
    }.getOrDefault(false)

    fun remove(ctx: Context, contactId: Long) {
        runCatching { ctx.contentResolver.delete(Data.CONTENT_URI, "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(contactId.toString(), Mime)) }
        cache.remove(contactId)
    }

    /** Reads the picture small enough, then crops its middle to the poster's shape. */
    private fun fit(ctx: Context, uri: Uri, W: Int, H: Int): Bitmap? {
        val cr = ctx.contentResolver
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
        if (b.outWidth <= 0 || b.outHeight <= 0) return null
        var sample = 1
        while (b.outWidth / (sample * 2) >= W && b.outHeight / (sample * 2) >= H) sample *= 2
        var src = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        // Photos taken sideways carry their turn in EXIF.
        val rot = runCatching {
            cr.openInputStream(uri)?.use { androidx.exifinterface.media.ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        if (rot != 0) src = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
        val scale = maxOf(W.toFloat() / src.width, H.toFloat() / src.height)
        val cw = (W / scale).toInt().coerceAtMost(src.width)
        val ch = (H / scale).toInt().coerceAtMost(src.height)
        val crop = Bitmap.createBitmap(src, (src.width - cw) / 2, (src.height - ch) / 2, cw, ch)
        return Bitmap.createScaledBitmap(crop, W, H, true)
    }

    // ---------- Profile photos ----------

    /**
     * Sets the contact's own photo (the round picture): saved the standard way, so it shows in
     * every app and syncs with the contact's account.
     */
    fun setPhoto(ctx: Context, rawId: Long, picture: Uri): Boolean = runCatching {
        val bmp = fit(ctx, picture, 720, 720) ?: return false
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        val target = Uri.withAppendedPath(
            android.content.ContentUris.withAppendedId(android.provider.ContactsContract.RawContacts.CONTENT_URI, rawId),
            android.provider.ContactsContract.RawContacts.DisplayPhoto.CONTENT_DIRECTORY,
        )
        ctx.contentResolver.openAssetFileDescriptor(target, "rw")?.use { fd ->
            fd.createOutputStream().use { it.write(out.toByteArray()) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun removePhoto(ctx: Context, contactId: Long) {
        runCatching {
            ctx.contentResolver.delete(
                Data.CONTENT_URI, "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=?",
                arrayOf(contactId.toString(), android.provider.ContactsContract.CommonDataKinds.Photo.CONTENT_ITEM_TYPE),
            )
        }
    }
}
