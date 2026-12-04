package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional user-authorized AccessibilityService for basic system navigation gestures
 * (Home, Back, Recents, Notifications Shade). Never reads window content or bypasses security.
 */
class JarvisAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally passive; actions occur only when explicitly invoked by the user.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    companion object {
        @Volatile
        var instance: JarvisAccessibilityService? = null
            private set

        fun performHome(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_HOME) == true
        fun performBack(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_BACK) == true
        fun performRecents(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_RECENTS) == true
        fun openNotificationsShade(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true
    }
}
