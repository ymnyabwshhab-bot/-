package com.ncorti.kotlin.template.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class WhatsAppAutoService : AccessibilityService() {

    companion object {
        var shouldAutoSend = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (!shouldAutoSend) return

        val rootNode = rootInActiveWindow ?: return
        val sendButtonNodes = rootNode.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")
            .ifEmpty { rootNode.findAccessibilityNodeInfosByViewId("com.whatsapp.w4b:id/send") }

        for (node in sendButtonNodes) {
            if (node != null && node.isClickable) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                shouldAutoSend = false
                performGlobalAction(GLOBAL_ACTION_BACK)
                performGlobalAction(GLOBAL_ACTION_BACK)
                break
            }
        }
    }

    override fun onInterrupt() {
        shouldAutoSend = false
    }
}
