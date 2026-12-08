package com.personalvault.app.core.platform

import android.app.Activity
import android.view.WindowManager

/**
 * Controls window-level screenshot and recent-apps preview protection.
 */
object SecureWindowController {
    fun applyRecentAppsProtection(activity: Activity, protect: Boolean) {
        if (protect) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
