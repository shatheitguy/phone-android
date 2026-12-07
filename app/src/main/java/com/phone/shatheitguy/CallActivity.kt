package com.phone.shatheitguy

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.phone.shatheitguy.telecom.Calls
import com.phone.shatheitguy.ui.InCallScreen
import com.phone.shatheitguy.ui.PhoneTheme

/**
 * The incoming and ongoing call screen. It shows over the lock screen and turns the screen on,
 * and is never hidden behind App Lock — you can always answer and hang up.
 */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        com.phone.shatheitguy.ui.applyRotation(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.isNavigationBarContrastEnforced = false
        useHighRefreshRate()
        handle(intent)
        setFinishOnTouchOutside(false)
        // Back never closes the call screen during a call (it would drop you onto the lock screen);
        // Home leaves it, and the green bar brings it back.
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (Calls.all.isEmpty()) finishAndRemoveTask() }
        })
        setContent {
            PhoneTheme(lockable = false, forceDark = true) {
                InCallScreen(onFinish = { finishAndRemoveTask() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        com.phone.shatheitguy.ui.applyRotation(this)
        useHighRefreshRate()
        Calls.screenShowing = true
        // The call screen is up: turn the incoming-call notification into a quiet one.
        Calls.service?.let { com.phone.shatheitguy.telecom.CallNotifier.update(it) }
    }

    override fun onPause() {
        super.onPause()
        Calls.screenShowing = false
    }

    private fun handle(i: Intent?) {
        if (i?.action == ActionAnswer) Calls.answer()
    }

    /** The volume buttons silence the ringer, like on iPhone. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) && Calls.ringing != null) {
            runCatching { getSystemService(TelecomManager::class.java)?.silenceRinger() }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val ActionAnswer = "com.phone.shatheitguy.ANSWER"
        fun intent(ctx: Context) = Intent(ctx, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
