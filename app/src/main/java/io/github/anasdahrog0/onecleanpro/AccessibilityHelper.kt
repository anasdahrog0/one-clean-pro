package io.github.anasdahrog0.onecleanpro

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager

object AccessibilityHelper {

    /** Test seam: lets the renderer show the screens as they look with the service on. */
    @Volatile
    var overrideForTests: Boolean? = null

    fun isEnabled(context: Context): Boolean {
        overrideForTests?.let { return it }
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val expected = ComponentName(context, CleanerService::class.java)
        val enabled = try {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        } catch (t: Throwable) {
            return false
        }
        return enabled.any { info ->
            val id = info.id ?: return@any false
            ComponentName.unflattenFromString(id) == expected
        }
    }

    /** Opens the recents screen so he can swipe the background apps away himself. */
    fun openRecents(): Boolean = try {
        CleanerService.instance?.performGlobalAction(
            android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS
        ) ?: false
    } catch (t: Throwable) {
        false
    }

    fun openSettings(activity: Activity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (t: Throwable) {
            try {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (ignored: Throwable) {
                // Nothing else to try; the setup screen already explains the manual path.
            }
        }
    }
}
