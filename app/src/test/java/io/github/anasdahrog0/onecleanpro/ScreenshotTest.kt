package io.github.anasdahrog0.onecleanpro

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.view.View
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders the real screens at 1080x2340 in Arabic RTL so they can be looked at as pixels
 * before anything ships. Not a substitute for the phone; it catches layout, RTL and number
 * order mistakes that no unit test sees.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @org.junit.Before
    fun stillFrames() {
        MainActivity.animateTabs = false
    }

    private val gb = 1024L * 1024L * 1024L

    /** A stand-in app icon so the renders show the row the way the phone will draw it. */
    private fun icon(color: Int, letter: String): Drawable {
        val size = 144
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = color
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 36f, 36f, paint)
        paint.color = Color.WHITE
        paint.textSize = 78f
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val metrics = paint.fontMetrics
        canvas.drawText(letter, size / 2f, size / 2f - (metrics.ascent + metrics.descent) / 2f, paint)
        return BitmapDrawable(RuntimeEnvironment.getApplication().resources, bitmap)
    }

    private val apps = listOf(
        InstalledApps.App("com.whatsapp", "WhatsApp", icon(Color.parseColor("#25D366"), "W")),
        InstalledApps.App("com.instagram.android", "Instagram", icon(Color.parseColor("#C13584"), "I")),
        InstalledApps.App("com.google.android.gm", "Gmail", icon(Color.parseColor("#D93025"), "G")),
        InstalledApps.App("org.telegram.messenger", "Telegram", icon(Color.parseColor("#2AABEE"), "T")),
        InstalledApps.App("com.facebook.katana", "Facebook", icon(Color.parseColor("#1877F2"), "F"))
    )

    private val cacheBytes = mapOf(
        "com.whatsapp" to (1.49 * gb).toLong(),
        "com.instagram.android" to (1.10 * gb).toLong(),
        "com.google.android.gm" to (0.90 * gb).toLong(),
        "org.telegram.messenger" to (640L * 1024L * 1024L),
        "com.facebook.katana" to (470L * 1024L * 1024L)
    )

    private fun layout(activity: Activity) {
        // The tab container fades in on a real phone; a still must show the settled state.
        activity.findViewById<View>(R.id.container)?.let {
            it.animate().cancel()
            it.alpha = 1f
            it.translationY = 0f
        }
        val root: View = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2340)
    }

    private fun shoot(activity: Activity, name: String) {
        val root: View = activity.window.decorView
        val w = 1080
        val h = 2340
        root.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, w, h)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        val out = File("/downloads/preview")
        out.mkdirs()
        FileOutputStream(File(out, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    private fun prepare(selected: Set<String> = setOf("com.whatsapp", "com.instagram.android", "com.google.android.gm")) {
        StorageInfo.overrideForTests = StorageInfo.Snapshot(freeBytes = 45L * gb, totalBytes = 128L * gb)
        InstalledApps.overrideForTests = apps
        CacheSizes.overrideForTests = cacheBytes
        val context = RuntimeEnvironment.getApplication()
        Prefs.setSelected(context, selected)
        val day = 24L * 60L * 60L * 1000L
        CleanHistory.markAt(context, "com.whatsapp", System.currentTimeMillis() - 3 * day)
        CleanHistory.markAt(context, "com.instagram.android", System.currentTimeMillis() - day)
        Prefs.setExcluded(context, setOf("org.telegram.messenger"))
        AccessibilityHelper.overrideForTests = true
        LastRun.save(
            context,
            RunRecord(
                at = System.currentTimeMillis() - 2 * day,
                total = 5,
                cleared = 3,
                dry = false,
                status = 0,
                log = listOf("run ended: status=0 cleared=3 skipped=0")
            )
        )
    }

    private fun done() {
        StorageInfo.overrideForTests = null
        InstalledApps.overrideForTests = null
        CacheSizes.overrideForTests = null
        AccessibilityHelper.overrideForTests = null
    }

    @Test
    fun homeScreen() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().supportFragmentManager.executePendingTransactions()
            val percent = c.get().findViewById<android.widget.TextView>(R.id.ring_percent)
            val used = c.get().findViewById<android.widget.TextView>(R.id.row_used_value)
            assertTrue("percent: ${percent.text}", percent.text.contains("64"))
            assertTrue("used: ${used.text}", used.text.contains("\u206683.0\u2069"))
            shoot(c.get(), "home")
        } finally {
            done()
        }
    }

    @Test
    fun appsScreen() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_APPS)
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "apps")
        } finally {
            done()
        }
    }

    @Test
    fun settingsScreen() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_SETTINGS)
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "settings")
        } finally {
            done()
        }
    }

    @Test
    fun settingsLower() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_SETTINGS)
            c.get().supportFragmentManager.executePendingTransactions()
            layout(c.get())
            val list = c.get().findViewById<android.widget.ListView>(R.id.settings_list)
            list.scrollListBy(1050)
            layout(c.get())
            shoot(c.get(), "settings-lower")
        } finally {
            done()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-night-xxhdpi")
    fun settingsDark() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_SETTINGS)
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "settings-dark")
        } finally {
            done()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-night-xxhdpi")
    fun appsDark() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_APPS)
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "apps-dark")
        } finally {
            done()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-night-xxhdpi")
    fun homeDark() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "home-dark")
        } finally {
            done()
        }
    }

    @Test
    fun homeEmpty() {
        StorageInfo.overrideForTests = StorageInfo.Snapshot(freeBytes = 0L, totalBytes = 128L * gb)
        InstalledApps.overrideForTests = emptyList()
        CacheSizes.overrideForTests = emptyMap()
        Prefs.setSelected(RuntimeEnvironment.getApplication(), emptySet())
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().supportFragmentManager.executePendingTransactions()
            shoot(c.get(), "home-empty")
        } finally {
            done()
        }
    }

    @Test
    fun runInProgress() {
        CleanRun.begin(12, false)
        CleanRun.currentIndex = 3
        CleanRun.currentLabel = "WhatsApp"
        CleanRun.cleared = 3
        // The phase line is real UI copy: take it from the resources, never a literal.
        CleanRun.phase = org.robolectric.RuntimeEnvironment.getApplication().getString(R.string.phase_finding_button)
        CleanRun.log("run started: 12 apps, dry=false")
        CleanRun.log("opened settings for WhatsApp (com.whatsapp)")
        CleanRun.log("storage row tapped: 'استخدام سعة التخزين'")
        CleanRun.log("clear button tapped: 'مسح التخزين المؤقت'")
        CleanRun.log("cleared WhatsApp in 940 ms")
        val c = Robolectric.buildActivity(RunActivity::class.java).setup()
        shoot(c.get(), "run")
    }


    @Test
    fun runStopped() {
        CleanRun.begin(12, false)
        CleanRun.status = CleanRun.STATUS_STOPPED
        CleanRun.currentIndex = 4
        CleanRun.currentLabel = "Instagram"
        CleanRun.cleared = 3
        CleanRun.skipped = 1
        CleanRun.log("timeout in STORAGE for com.instagram.android")
        CleanRun.log("visible: " + Numbers.ltr("التطبيقات"))
        CleanRun.log("visible: " + Numbers.ltr("Instagram"))
        CleanRun.log("visible: " + Numbers.ltr("استخدام سعة التخزين"))
        val c = Robolectric.buildActivity(RunActivity::class.java).setup()
        shoot(c.get(), "run-stopped")
    }

    // ---- English / LTR: the same three screens with the app language set to English.

    private fun <T> inEnglish(body: () -> T): T {
        val context = RuntimeEnvironment.getApplication()
        Prefs.setLanguage(context, Prefs.LANG_EN)
        try {
            return body()
        } finally {
            Prefs.setLanguage(context, Prefs.LANG_AR)
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun homeEn() {
        prepare()
        try {
            inEnglish {
                val c = Robolectric.buildActivity(MainActivity::class.java).setup()
                c.get().supportFragmentManager.executePendingTransactions()
                shoot(c.get(), "home-en")
            }
        } finally {
            done()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun appsEn() {
        prepare()
        try {
            inEnglish {
                val c = Robolectric.buildActivity(MainActivity::class.java).setup()
                c.get().showTab(MainActivity.TAB_APPS)
                c.get().supportFragmentManager.executePendingTransactions()
                shoot(c.get(), "apps-en")
            }
        } finally {
            done()
        }
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun settingsEn() {
        prepare()
        try {
            inEnglish {
                val c = Robolectric.buildActivity(MainActivity::class.java).setup()
                c.get().showTab(MainActivity.TAB_SETTINGS)
                c.get().supportFragmentManager.executePendingTransactions()
                shoot(c.get(), "settings-en")
            }
        } finally {
            done()
        }
    }


    // ---- the floating pill shown during a run

    private fun shootOverlay(name: String) {
        val context = RuntimeEnvironment.getApplication()
        CleanRun.begin(12, false)
        val view = RunOverlay.buildView(context) { }
        view.findViewById<android.widget.TextView>(R.id.overlay_count).text =
            context.getString(R.string.overlay_count, Numbers.ltr(3), Numbers.ltr(12))
        view.findViewById<android.widget.TextView>(R.id.overlay_time).text =
            context.getString(R.string.overlay_time, Numbers.ltr(RunOverlay.elapsed(96_000)))
        val w = 1080
        val h = 260
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.parseColor("#E9EAEE"))
        canvas.translate((w - view.measuredWidth) / 2f, 40f)
        view.draw(canvas)
        val out = File("/downloads/preview")
        out.mkdirs()
        FileOutputStream(File(out, "$name.png")).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun overlayPill() {
        shootOverlay("overlay")
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    fun overlayPillEn() {
        shootOverlay("overlay-en")
    }

    @Test
    fun settingsBottom() {
        prepare()
        try {
            val c = Robolectric.buildActivity(MainActivity::class.java).setup()
            c.get().showTab(MainActivity.TAB_SETTINGS)
            c.get().supportFragmentManager.executePendingTransactions()
            layout(c.get())
            val list = c.get().findViewById<android.widget.ListView>(R.id.settings_list)
            list.scrollListBy(4000)
            layout(c.get())
            shoot(c.get(), "settings-bottom")
        } finally {
            done()
        }
    }

    @Test
    fun cacheDetail() {
        prepare()
        try {
            val c = Robolectric.buildActivity(CacheDetailActivity::class.java).setup()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            layout(c.get())
            shoot(c.get(), "cache-detail")
        } finally {
            done()
        }
    }
}
