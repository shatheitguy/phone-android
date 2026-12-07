package com.phone.shatheitguy.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Contacts and recent calls, kept up to date while the app is open and observable from Compose. */
class PhoneStore private constructor(private val app: Context) {
    var contacts by mutableStateOf<List<ContactSummary>>(emptyList())
        private set
    var calls by mutableStateOf<List<CallEntry>>(emptyList())
        private set
    var missed by mutableIntStateOf(0)
        private set
    /** Contacts have been read at least once (from the copy on disk or from Android). */
    var loaded by mutableStateOf(false)
        private set
    /** Recent calls have been read at least once; until then lists show nothing rather than "No Recents". */
    var callsLoaded by mutableStateOf(false)
        private set
    /** Bumped whenever contacts change, so open contact cards reload. */
    var contactsVersion by mutableIntStateOf(0)
        private set

    /** Number key → contact, for naming calls. */
    private var byNumber: Map<String, ContactSummary> = emptyMap()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var contactsJob: Job? = null
    private var callsJob: Job? = null
    private var watchingContacts = false
    private var watchingCalls = false

    fun has(perm: String) = app.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED
    val canContacts get() = has(Manifest.permission.READ_CONTACTS)
    val canCalls get() = has(Manifest.permission.READ_CALL_LOG)

    private val contactsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = reloadContacts(debounce = true)
    }
    private val callsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = reloadCalls(debounce = true)
    }

    init {
        // Show what we had last time straight away; the real data replaces it when it's read.
        scope.launch {
            val cached = withContext(Dispatchers.IO) {
                (if (canContacts) StoreCache.loadContacts(app) else null) to (if (canCalls) StoreCache.loadCalls(app) else null)
            }
            cached.first?.let { list -> if (!loaded) applyContacts(list) }
            cached.second?.let { (list, m) -> if (!callsLoaded) { calls = list; missed = m; callsLoaded = true } }
        }
    }

    private fun applyContacts(list: List<ContactSummary>) {
        contacts = list
        byNumber = HashMap<String, ContactSummary>().also { m -> list.forEach { c -> c.numbers.forEach { n -> m.putIfAbsent(Numbers.key(n), c) } } }
        contactsVersion++
        loaded = true
        // Names in Recents come from contacts.
        if (calls.isNotEmpty()) calls = calls.toList()
    }

    fun start() {
        if (!watchingContacts && canContacts) runCatching {
            app.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contactsObserver)
            watchingContacts = true
        }
        if (!watchingCalls && canCalls) runCatching {
            app.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, callsObserver)
            watchingCalls = true
        }
        reloadContacts()
        reloadCalls()
    }

    fun stop() {
        runCatching { app.contentResolver.unregisterContentObserver(contactsObserver) }
        runCatching { app.contentResolver.unregisterContentObserver(callsObserver) }
        watchingContacts = false
        watchingCalls = false
    }

    var sortByLast = false

    fun reloadContacts(debounce: Boolean = false) {
        contactsJob?.cancel()
        contactsJob = scope.launch {
            if (debounce) delay(250)
            if (!canContacts) { if (contacts.isNotEmpty()) contacts = emptyList(); loaded = true; return@launch }
            val list = withContext(Dispatchers.IO) { runCatching { ContactsRepo.loadAll(app, sortByLast) }.getOrNull() } ?: return@launch
            // Nothing changed (the usual case when coming back to the app): leave the screen alone, no flicker.
            if (loaded && list == contacts) return@launch
            applyContacts(list)
            withContext(Dispatchers.IO) { StoreCache.saveContacts(app, list) }
        }
    }

    fun reloadCalls(debounce: Boolean = false) {
        callsJob?.cancel()
        callsJob = scope.launch {
            if (debounce) delay(250)
            if (!canCalls) { if (calls.isNotEmpty()) calls = emptyList(); missed = 0; callsLoaded = true; return@launch }
            val (list, m) = withContext(Dispatchers.IO) { CallLogRepo.load(app) to CallLogRepo.unseenMissed(app) }
            if (m != missed) missed = m
            if (callsLoaded && list == calls) return@launch
            calls = list
            callsLoaded = true
            withContext(Dispatchers.IO) { StoreCache.saveCalls(app, list, m) }
        }
    }

    fun contactFor(number: String): ContactSummary? =
        if (number.isBlank()) null else byNumber[Numbers.key(number)]?.takeIf { c -> c.numbers.any { Numbers.same(it, number) } }

    fun nameFor(e: CallEntry): String? = contactFor(e.number)?.name ?: e.name

    companion object {
        @Volatile private var inst: PhoneStore? = null
        fun get(ctx: Context): PhoneStore = inst ?: synchronized(this) { inst ?: PhoneStore(ctx.applicationContext).also { inst = it } }
    }
}
