package io.github.anasdahrog0.onecleanpro

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import io.github.anasdahrog0.onecleanpro.databinding.ActivityRunBinding

class RunActivity : BaseActivity() {

    companion object {
        const val EXTRA_PACKAGES = "extra_packages"
        const val EXTRA_DRY = "extra_dry"
        const val EXTRA_AUTOSTART = "extra_autostart"
        const val EXTRA_SHOW_RESULT = "extra_show_result"
    }

    private lateinit var binding: ActivityRunBinding
    private val handler = Handler(Looper.getMainLooper())

    private var packages: List<String> = emptyList()
    private var dryRequested = false
    private var startAttempts = 0
    private var logExpanded = false

    private val poller = object : Runnable {
        override fun run() {
            render()
            if (CleanRun.status == CleanRun.STATUS_RUNNING) handler.postDelayed(this, 300)
        }
    }

    private val startRetry = object : Runnable {
        override fun run() {
            if (tryStart()) return
            startAttempts++
            if (startAttempts < 15) {
                handler.postDelayed(this, 200)
            } else {
                showMessage(getString(R.string.run_failed_title), getString(R.string.run_service_missing))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRunBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyInsets(binding.root)

        binding.btnStop.setOnClickListener { stopRun() }
        binding.btnClose.setOnClickListener { finish() }
        binding.logHeader.setOnClickListener { setLogExpanded(!logExpanded) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (CleanRun.status == CleanRun.STATUS_RUNNING) stopRun()
                finish()
            }
        })

        packages = intent.getStringArrayListExtra(EXTRA_PACKAGES) ?: emptyList()
        if (intent.getBooleanExtra(EXTRA_AUTOSTART, false)) {
            startRun(packages, intent.getBooleanExtra(EXTRA_DRY, Prefs.dryRun(this)))
        }
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTOSTART, false)) {
            val requested = intent.getStringArrayListExtra(EXTRA_PACKAGES) ?: emptyList()
            startRun(requested, intent.getBooleanExtra(EXTRA_DRY, Prefs.dryRun(this)))
        }
        render()
    }

    override fun onResume() {
        super.onResume()
        RunOverlay.hideIfIdle()
        render()
        if (CleanRun.status == CleanRun.STATUS_RUNNING) {
            handler.removeCallbacks(poller)
            handler.post(poller)
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(poller)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun startRun(requested: List<String>, dry: Boolean) {
        if (requested.isEmpty()) {
            showMessage(getString(R.string.run_failed_title), getString(R.string.run_service_missing))
            return
        }
        packages = requested
        dryRequested = dry
        startAttempts = 0
        handler.removeCallbacks(startRetry)
        binding.resultBox.visibility = View.GONE
        binding.runBox.visibility = View.VISIBLE
        binding.dryBanner.visibility = if (dry) View.VISIBLE else View.GONE
        setLogExpanded(false)
        if (!tryStart()) handler.postDelayed(startRetry, 200)
    }

    private fun tryStart(): Boolean {
        val service = CleanerService.instance ?: return false
        if (CleanRun.status == CleanRun.STATUS_RUNNING) return true
        val targets = packages.mapNotNull { pkg ->
            InstalledApps.labelOf(this, pkg)?.let { Target(pkg, it) }
        }.sortedBy { it.label }
        if (targets.isEmpty()) {
            showMessage(getString(R.string.run_failed_title), getString(R.string.run_service_missing))
            return true
        }
        service.start(targets, dryRequested)
        handler.removeCallbacks(poller)
        handler.post(poller)
        return true
    }

    private fun stopRun() {
        val service = CleanerService.instance
        if (service != null) {
            service.requestStop()
        } else {
            CleanRun.status = CleanRun.STATUS_STOPPED
        }
        render()
    }

    private fun setLogExpanded(expanded: Boolean) {
        logExpanded = expanded
        binding.log.visibility = if (expanded) View.VISIBLE else View.GONE
        binding.logToggle.setText(if (expanded) R.string.action_hide else R.string.action_show)
    }

    private fun showMessage(title: String, body: String) {
        binding.headerTitle.text = title
        binding.runBox.visibility = View.GONE
        binding.dryBanner.visibility = View.GONE
        binding.resultBox.visibility = View.VISIBLE
        binding.resultTitle.text = title
        binding.resultBody.text = body
        binding.log.text = CleanRun.logSnapshot().takeLast(20).joinToString("\n") { Numbers.ltr(it) }
        setLogExpanded(true)
    }

    private fun render() {
        val running = CleanRun.status == CleanRun.STATUS_RUNNING
        binding.log.text = CleanRun.logSnapshot().takeLast(20).joinToString("\n") { Numbers.ltr(it) }

        binding.headerTitle.setText(R.string.run_title)

        if (running) {
            binding.runBox.visibility = View.VISIBLE
            binding.resultBox.visibility = View.GONE
            binding.dryBanner.visibility = if (CleanRun.dryRun) View.VISIBLE else View.GONE
            binding.currentApp.text = CleanRun.currentLabel.ifEmpty { getString(R.string.run_starting) }
            binding.counter.text = getString(
                R.string.run_counter,
                Numbers.ltr(minOf(CleanRun.currentIndex + 1, maxOf(CleanRun.total, 1))),
                Numbers.ltr(CleanRun.total)
            )
            setBar(binding.progressFill, binding.progressRest, CleanRun.currentIndex, maxOf(CleanRun.total, 1))
            binding.phase.text = CleanRun.phase.ifEmpty { getString(R.string.run_starting) }
            binding.logToggle.setText(if (logExpanded) R.string.action_hide else R.string.action_show)
            return
        }

        binding.runBox.visibility = View.GONE
        binding.dryBanner.visibility = View.GONE
        binding.resultBox.visibility = View.VISIBLE

        val unit = getString(R.string.unit_gb)
        binding.resultExtra.text = getString(
            R.string.run_free_now,
            Numbers.gb(StorageInfo.read().freeBytes) + " " + unit
        )

        when (CleanRun.status) {
            CleanRun.STATUS_DONE -> {
                binding.resultTitle.setText(R.string.run_done_title)
                binding.resultBody.text = resources.getQuantityString(
                    R.plurals.cleared_apps, CleanRun.cleared, Numbers.ltr(CleanRun.cleared)
                )
            }

            CleanRun.STATUS_STOPPED -> {
                binding.resultTitle.setText(R.string.run_stopped_title)
                binding.resultBody.text = resources.getQuantityString(
                    R.plurals.stopped_apps, CleanRun.cleared, Numbers.ltr(CleanRun.cleared)
                )
                setLogExpanded(true)
            }

            CleanRun.STATUS_FAILED -> {
                binding.resultTitle.setText(R.string.run_failed_title)
                binding.resultBody.text = resources.getQuantityString(
                    R.plurals.failed_apps, CleanRun.cleared, Numbers.ltr(CleanRun.cleared)
                )
                setLogExpanded(true)
            }

            else -> {
                binding.resultTitle.setText(R.string.run_title)
                binding.resultBody.text = ""
            }
        }
    }

    private fun setBar(fill: View, rest: View, value: Int, max: Int) {
        val safeMax = if (max <= 0) 1 else max
        val clamped = value.coerceIn(0, safeMax)
        (fill.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.weight = clamped.toFloat()
            fill.layoutParams = it
        }
        (rest.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.weight = (safeMax - clamped).toFloat()
            rest.layoutParams = it
        }
    }
}
