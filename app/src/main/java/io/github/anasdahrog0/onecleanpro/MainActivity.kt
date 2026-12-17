package io.github.anasdahrog0.onecleanpro

import android.content.Intent
import android.os.Bundle
import androidx.core.content.ContextCompat
import io.github.anasdahrog0.onecleanpro.databinding.ActivityMainBinding

/**
 * Three pages, each with one job: the dashboard, the app list, and settings.
 * The app list is a page of its own - it is the thing he actually came for.
 */
class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding

    private val homeFragment = HomeFragment()
    private val appsFragment = AppsFragment()
    private val settingsFragment = SettingsFragment()

    private var currentTab = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets(binding.root)

        binding.navHome.setOnClickListener { showTab(TAB_HOME) }
        binding.navApps.setOnClickListener { showTab(TAB_APPS) }
        binding.navSettings.setOnClickListener { showTab(TAB_SETTINGS) }
        showTab(TAB_HOME)
    }

    override fun onResume() {
        super.onResume()
        // Coming back from the accessibility settings must never start anything: he picks the
        // apps and presses start himself.
        currentFragment()?.refresh()
    }

    fun showTab(tab: Int) {
        if (tab == currentTab) {
            currentFragment()?.refresh()
            return
        }
        currentTab = tab
        val fragment = when (tab) {
            TAB_HOME -> homeFragment
            TAB_APPS -> appsFragment
            else -> settingsFragment
        }
        supportFragmentManager.beginTransaction().replace(R.id.container, fragment).commit()
        // The screen arrives softly: a short fade with a small upward drift. Animating the
        // container keeps a single screen on screen, so nothing is drawn twice mid-swap.
        if (!animateTabs) return
        val container = findViewById<android.view.View>(R.id.container)
        container.animate().cancel()
        container.alpha = 0f
        container.translationY = 8f * resources.displayMetrics.density
        container.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(190L)
            .setInterpolator(android.view.animation.DecelerateInterpolator())
            .start()
        styleNav()
    }

    fun startRun() {
        val installed = InstalledApps.launchable(this).map { it.pkg }.toSet()
        val excluded = Prefs.excluded(this)
        val selected = RunQueue.choose(Prefs.selected(this), installed, excluded)
        if (selected.isEmpty()) {
            // Nothing picked means nothing to clean. Never choose apps for him.
            showTab(TAB_APPS)
            return
        }
        startActivity(
            Intent(this, RunActivity::class.java)
                .putStringArrayListExtra(RunActivity.EXTRA_PACKAGES, ArrayList(selected))
                .putExtra(RunActivity.EXTRA_DRY, Prefs.dryRun(this))
                .putExtra(RunActivity.EXTRA_AUTOSTART, true)
        )
    }

    private fun currentFragment(): Refreshable? = when (currentTab) {
        TAB_HOME -> homeFragment
        TAB_APPS -> appsFragment
        TAB_SETTINGS -> settingsFragment
        else -> null
    }

    private fun styleNav() {
        val accent = ContextCompat.getColor(this, R.color.accent)
        val idle = ContextCompat.getColor(this, R.color.text_secondary)
        binding.navHome.setTextColor(if (currentTab == TAB_HOME) accent else idle)
        binding.navApps.setTextColor(if (currentTab == TAB_APPS) accent else idle)
        binding.navSettings.setTextColor(if (currentTab == TAB_SETTINGS) accent else idle)
    }

    companion object {

        /** Off in the screenshot harness, where a still must show the settled screen. */
        @JvmStatic
        var animateTabs = true
        const val TAB_HOME = 0
        const val TAB_APPS = 1
        const val TAB_SETTINGS = 2
    }
}
