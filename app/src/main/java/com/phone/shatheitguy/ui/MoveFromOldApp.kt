package com.phone.shatheitguy.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.phone.shatheitguy.telecom.Dialer
import kotlinx.coroutines.delay

/**
 * Phone was published as com.photos.phone up to 1.1.x. Its updater installs this app (a new package)
 * next to it, so this walks the person through the last two steps: make this the default phone app,
 * then remove the old copy. Contacts, call history, favourites and blocked numbers belong to Android,
 * so nothing is lost.
 */
object OldApp {
    const val Package = "com.photos.phone"

    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(Package, 0) }.isSuccess

    fun uninstall(ctx: Context) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$Package"))) }
    }
}

@Composable
fun MoveFromOldApp() {
    val ctx = LocalContext.current
    var old by remember { mutableStateOf(OldApp.installed(ctx)) }
    var isDefault by remember { mutableStateOf(Dialer.isDefault(ctx)) }
    var later by rememberSaveable { mutableStateOf(false) }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isDefault = Dialer.isDefault(ctx) }
    // Follow along while the person is in Settings or the uninstall dialog.
    LaunchedEffect(old) {
        while (old) {
            delay(1500)
            old = OldApp.installed(ctx)
            isDefault = Dialer.isDefault(ctx)
        }
    }
    if (!old || later) return
    if (!isDefault) {
        ConfirmDialog(
            "Finish Moving Phone",
            "This is the new Phone app. Make it your default phone app so your calls come here, then the old copy can be removed. " +
                "Contacts, call history and favourites stay as they are.",
            "Set as Default", destructive = false,
            onDismiss = { later = true },
        ) {
            Dialer.roleIntent(ctx)?.let { role.launch(it) }
                ?: runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        }
    } else {
        ConfirmDialog(
            "Remove the Old Phone App",
            "Your calls now go through this app. Remove the old copy so there's only one Phone on your home screen.",
            "Remove", destructive = true,
            onDismiss = { later = true },
        ) { OldApp.uninstall(ctx) }
    }
}
