package io.github.anasdahrog0.onecleanpro

import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import java.util.Locale

/**
 * Lists apps that have a launcher entry. That is all this app needs, and it is why
 * no package-visibility permission is declared.
 */
object InstalledApps {

    data class App(val pkg: String, val label: String, val icon: Drawable?)

    /** Test seam: the renderer has no real launcher, so it can hand in a list. */
    @Volatile
    var overrideForTests: List<App>? = null

    fun launchable(context: Context): List<App> {
        overrideForTests?.let { return it }
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = try {
            pm.queryIntentActivities(intent, 0)
        } catch (t: Throwable) {
            emptyList()
        }
        val seen = HashSet<String>()
        val out = ArrayList<App>()
        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            if (!seen.add(pkg)) continue
            val label = try {
                info.loadLabel(pm).toString()
            } catch (t: Throwable) {
                pkg
            }
            val icon = try {
                info.loadIcon(pm)
            } catch (t: Throwable) {
                null
            }
            out.add(App(pkg, label, icon))
        }
        out.sortBy { it.label.lowercase(Locale.getDefault()) }
        return out
    }

    fun labelOf(context: Context, pkg: String): String? = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (t: Throwable) {
        null
    }
}
