package com.phone.shatheitguy

import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableIntStateOf
import com.phone.shatheitguy.data.Numbers
import com.phone.shatheitguy.data.PhoneStore
import com.phone.shatheitguy.ui.AppPrefs
import com.phone.shatheitguy.ui.AppState
import com.phone.shatheitguy.ui.PhoneRoot
import com.phone.shatheitguy.ui.PhoneTab
import com.phone.shatheitguy.ui.PhoneTheme
import com.phone.shatheitguy.ui.Route
import com.phone.shatheitguy.ui.SetupGate

class MainActivity : ComponentActivity() {
    private val resumeTick = mutableIntStateOf(0)
    private lateinit var app: AppState
    private lateinit var store: PhoneStore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        com.phone.shatheitguy.ui.applyRotation(this)
        window.isNavigationBarContrastEnforced = false
        useHighRefreshRate()
        app = AppState(this)
        store = PhoneStore.get(this)
        store.sortByLast = AppPrefs.get(this).flag(SortByLast, false)
        handle(intent)
        setContent {
            PhoneTheme {
                SetupGate(resumeTick.intValue, onReady = { store.start() }) { PhoneRoot(app, store) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        store.start()
    }

    override fun onStop() {
        super.onStop()
        store.stop()
    }

    override fun onResume() {
        super.onResume()
        com.phone.shatheitguy.ui.applyRotation(this)
        useHighRefreshRate()
        resumeTick.intValue++
    }

    /** Opens the keypad for tel: links and dial requests from other apps, or the tab the call screen asked for. */
    private fun handle(i: Intent?) {
        i ?: return
        i.getStringExtra(ExtraTab)?.let { name ->
            PhoneTab.entries.firstOrNull { it.name == name }?.let { app.popTo(0); app.select(it) }
            return
        }
        when (i.action) {
            Intent.ACTION_DIAL, Intent.ACTION_VIEW, Intent.ACTION_CALL_BUTTON -> {
                val data = i.data
                when {
                    data?.scheme == "tel" -> {
                        app.dial = Numbers.normalize(data.schemeSpecificPart.orEmpty())
                        app.popTo(0)
                        app.select(PhoneTab.Keypad)
                    }
                    i.type == "vnd.android.cursor.dir/calls" -> { app.popTo(0); app.select(app.recentsTab) }
                    i.type == ContactsContract.Contacts.CONTENT_ITEM_TYPE || i.type == "vnd.android.cursor.item/person" ->
                        data?.lastPathSegment?.toLongOrNull()?.let { app.push(Route.Contact(it)) }
                    i.action != Intent.ACTION_VIEW -> { app.popTo(0); app.select(PhoneTab.Keypad) }
                }
            }
        }
    }

    companion object {
        const val ExtraTab = "tab"
        const val SortByLast = "sortByLast"
    }
}
