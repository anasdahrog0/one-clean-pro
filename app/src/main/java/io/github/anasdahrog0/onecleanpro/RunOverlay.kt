package io.github.anasdahrog0.onecleanpro

import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * A small pill that floats over the system settings screens while a run is going: which app,
 * how long it has been running, and a cancel button. It is deliberately small and pinned to the
 * top so it never sits on the button the service has to tap.
 *
 * Needs the "display over other apps" permission. Without it nothing is shown and the in-app
 * progress screen carries on as before.
 */
object RunOverlay {

    /** A pill left behind by a dead run is worse than no pill: it never outlives this. */
    private const val MAX_SHOWN_MS = 10 * 60 * 1000L

    private var root: View? = null
    private var manager: WindowManager? = null
    private var count: TextView? = null
    private var time: TextView? = null
    private var shownAt = 0L
    // lazy so the pure helpers below can be used without an Android main looper
    private val handler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private val ticker = object : Runnable {
        override fun run() {
            if (root == null) return
            if (!shouldStay(CleanRun.status, SystemClock.uptimeMillis() - shownAt)) {
                CleanRun.log("overlay closed itself: no run behind it")
                hide()
                return
            }
            time?.text = timeText()
            handler.postDelayed(this, 1_000L)
        }
    }

    /**
     * The pill is only correct while a run is actually going, and never past the hard cap.
     * Pure so it can be tested without a window.
     */
    fun shouldStay(status: Int, shownForMs: Long): Boolean =
        status == CleanRun.STATUS_RUNNING && shownForMs in 0..MAX_SHOWN_MS

    fun canDraw(context: Context): Boolean = try {
        Settings.canDrawOverlays(context)
    } catch (t: Throwable) {
        false
    }

    fun buildView(context: Context, onCancel: () -> Unit): View {
        val view = LayoutInflater.from(context).inflate(R.layout.overlay_run, null, false)
        // Cancel stops the run and takes the pill with it.
        view.findViewById<TextView>(R.id.overlay_cancel).setOnClickListener {
            hide()
            onCancel()
        }
        // Close only takes the pill away; the run carries on and the app screen still has stop.
        view.findViewById<TextView>(R.id.overlay_close).setOnClickListener { hide() }
        return view
    }

    /** @return true when the pill is on screen. */
    fun show(context: Context, onCancel: () -> Unit): Boolean {
        if (root != null) return true
        if (!canDraw(context)) return false
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            ?: return false
        val view = buildView(context, onCancel)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(context, 56)
        }
        return try {
            windowManager.addView(view, params)
            manager = windowManager
            root = view
            count = view.findViewById(R.id.overlay_count)
            time = view.findViewById(R.id.overlay_time)
            shownAt = SystemClock.uptimeMillis()
            update(0, CleanRun.total)
            handler.removeCallbacks(ticker)
            handler.postDelayed(ticker, 1_000L)
            true
        } catch (t: Throwable) {
            root = null
            CleanRun.log("overlay could not be shown: ${t.message}")
            false
        }
    }

    /** index is 0-based: the pill shows 1, 2, 3 the way a person counts. */
    fun update(index: Int, total: Int) {
        val view = count ?: return
        view.text = view.context.getString(
            R.string.overlay_count,
            Numbers.ltr(index + 1),
            Numbers.ltr(total.coerceAtLeast(1))
        )
    }

    fun hide() {
        handler.removeCallbacks(ticker)
        val view = root ?: return
        val addedBy = manager
        root = null
        count = null
        time = null
        manager = null
        // Remove through the same manager that added it, then through the context's one.
        if (remove(addedBy, view)) return
        val fallback = view.context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        if (fallback === addedBy || remove(fallback, view)) return
        CleanRun.log("overlay could not be removed")
    }

    private fun remove(windowManager: WindowManager?, view: View): Boolean {
        if (windowManager == null) return false
        return try {
            windowManager.removeViewImmediate(view)
            true
        } catch (notAttached: IllegalArgumentException) {
            // Already off screen, which is what we wanted.
            true
        } catch (t: Throwable) {
            CleanRun.log("overlay remove failed: ${t.message}")
            false
        }
    }

    /** A pill with no run behind it is stale; call this whenever one of our screens comes up. */
    fun hideIfIdle() {
        if (root == null) return
        if (CleanRun.status != CleanRun.STATUS_RUNNING) hide()
    }

    fun isShowing(): Boolean = root != null

    /** Elapsed time as people read it: 0:07, 1:42, 12:05. */
    fun elapsed(ms: Long): String {
        val safe = if (ms < 0) 0L else ms
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return minutes.toString() + ":" + (if (seconds < 10) "0" else "") + seconds
    }

    private fun timeText(): String {
        val view = time ?: return ""
        return view.context.getString(R.string.overlay_time, Numbers.ltr(elapsed(SystemClock.uptimeMillis() - shownAt)))
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
