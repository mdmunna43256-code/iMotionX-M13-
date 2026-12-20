package com.ahad.ai

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class AhadAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() { active = this }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Privacy-first: do not inspect, store, or transmit visible screen text.
    }
    override fun onInterrupt() {}
    override fun onDestroy() {
        if (active === this) active = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var active: AhadAccessibilityService? = null
        fun isEnabled(): Boolean = active != null
        fun goHome(): Boolean = active?.performGlobalAction(GLOBAL_ACTION_HOME) ?: false
        fun goBack(): Boolean = active?.performGlobalAction(GLOBAL_ACTION_BACK) ?: false
        fun showRecents(): Boolean = active?.performGlobalAction(GLOBAL_ACTION_RECENTS) ?: false
    }
}