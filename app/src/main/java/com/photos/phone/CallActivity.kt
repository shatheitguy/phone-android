package com.photos.phone

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.photos.phone.telecom.Calls
import com.photos.phone.ui.InCallScreen
import com.photos.phone.ui.PhoneTheme

/**
 * The incoming and ongoing call screen. It shows over the lock screen and turns the screen on,
 * and is never hidden behind App Lock — you can always answer and hang up.
 */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.isNavigationBarContrastEnforced = false
        useHighRefreshRate()
        handle(intent)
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
        useHighRefreshRate()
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
        const val ActionAnswer = "com.photos.phone.ANSWER"
        fun intent(ctx: Context) = Intent(ctx, CallActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}
