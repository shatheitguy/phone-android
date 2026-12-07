package com.phone.shatheitguy

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.phone.shatheitguy.telecom.Dialer

/** Other apps' "call this number" requests: places the call and closes right away. */
class CallIntentActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart.orEmpty()
        if (intent?.action == Intent.ACTION_CALL && number.isNotBlank()) Dialer.call(this, number)
        finish()
    }
}
