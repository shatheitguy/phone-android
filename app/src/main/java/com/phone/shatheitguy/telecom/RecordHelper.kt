package com.phone.shatheitguy.telecom

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Recording Helper. Android lets an app with an accessibility service on keep using the microphone
 * during a call, so microphone recordings aren't silent. It reads nothing and does nothing else.
 */
class RecordHelper : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
