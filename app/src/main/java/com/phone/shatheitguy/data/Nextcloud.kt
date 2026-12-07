package com.phone.shatheitguy.data

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Nextcloud contacts on Android come through DAVx5: it signs in to Nextcloud (CardDAV) and keeps the
 * address books in the phone's own contacts, so Phone, Messages and every other app see them,
 * offline too, with no sync code of our own. This only finds those address books and opens DAVx5.
 */
object Nextcloud {
    const val Davx5 = "at.bitfire.davdroid"

    /** DAVx5 address books show up as accounts of this type (one per address book). */
    fun isCardDav(type: String?) = type != null && (type.startsWith("bitfire.at.davdroid") || type.startsWith("at.bitfire.davdroid"))

    /** Address books DAVx5 is syncing into the phone's contacts. Slow-ish: call off the main thread. */
    fun addressBooks(ctx: Context): List<Account> =
        ContactsRepo.writableAccounts(ctx).filter { isCardDav(it.type) }

    fun installed(ctx: Context) = ctx.packageManager.getLaunchIntentForPackage(Davx5) != null

    /** Opens DAVx5, or its store page if it isn't installed yet. */
    fun open(ctx: Context) {
        ctx.packageManager.getLaunchIntentForPackage(Davx5)?.let {
            runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onSuccess { return }
        }
        val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$Davx5")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(store) }.onFailure {
            runCatching {
                ctx.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.davx5.com/download")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }
}
