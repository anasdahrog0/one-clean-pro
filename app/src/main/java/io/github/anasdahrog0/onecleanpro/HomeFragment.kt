package io.github.anasdahrog0.onecleanpro

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import io.github.anasdahrog0.onecleanpro.databinding.FragmentHomeBinding
import java.text.DateFormat
import java.util.Date

/** The dashboard: how full the phone is, which apps are chosen, and one action. */
class HomeFragment : Fragment(R.layout.fragment_home), Refreshable {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentHomeBinding.bind(view)

        binding.appsAction.setOnClickListener { (activity as? MainActivity)?.showTab(MainActivity.TAB_APPS) }
        binding.homeManage.setOnClickListener { (activity as? MainActivity)?.showTab(MainActivity.TAB_APPS) }
        binding.btnAction.setOnClickListener {
            val main = activity as? MainActivity ?: return@setOnClickListener
            if (AccessibilityHelper.isEnabled(requireContext())) {
                askForOverlayThen { main.startRun() }
            } else {
                AccessibilityHelper.openSettings(requireActivity())
            }
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        RunOverlay.hideIfIdle()
        refresh()
    }

    override fun refresh() {
        val b = _binding ?: return
        val context = b.root.context
        val unit = getString(R.string.unit_gb)
        val snapshot = StorageInfo.read()

        b.storageRing.fraction = snapshot.usedFraction
        b.ringPercent.text = Numbers.ltr((snapshot.usedFraction * 100).toInt().coerceIn(0, 100).toString() + "%")
        val used = snapshot.totalBytes - snapshot.freeBytes
        val total = snapshot.totalBytes.coerceAtLeast(1L)
        fun pct(part: Long): String =
            " (" + Numbers.ltr(((part * 100) / total).toInt().coerceIn(0, 100).toString() + "%") + ")"
        b.rowUsedValue.text = getString(R.string.storage_value, Numbers.gb(used), unit) + pct(used)
        b.rowFreeValue.text = getString(R.string.storage_value, Numbers.gb(snapshot.freeBytes), unit) + pct(snapshot.freeBytes)

        val chosen = Prefs.selected(context)
        // The measurement is a system query per app, so it runs off the main thread and the row
        // says so while it waits. Nothing here blocks the screen.
        b.rowCacheValue.setOnClickListener { openCacheDetail() }
        showCache(b, context, chosen, null)
        CacheSizes.measure(context.applicationContext, chosen) { result ->
            val view = _binding ?: return@measure
            showCache(view, context, chosen, result)
        }

        val last = LastRun.load(context)
        b.lastRun.text = if (last == null) {
            getString(R.string.clean_last_none)
        } else {
            val whenText = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(last.at))
            getString(
                R.string.home_last_run,
                whenText,
                resources.getQuantityString(R.plurals.cleared_apps, last.cleared, Numbers.ltr(last.cleared))
            )
        }

        b.headerVersion.text = try {
            "v" + (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "")
        } catch (t: Throwable) {
            ""
        }

        val enabled = AccessibilityHelper.isEnabled(context)
        b.btnAction.setText(if (enabled) R.string.clean_start else R.string.clean_enable)
        b.stateLine.text = if (enabled) getString(R.string.home_state_ready) else getString(R.string.clean_state_off_short)
    }

    /**
     * The floating pill needs "display over other apps". Ask once, in plain words, and if he says
     * no the run starts anyway with the normal in-app screen.
     */
    private fun askForOverlayThen(start: () -> Unit) {
        val context = requireContext()
        if (RunOverlay.canDraw(context) || Prefs.overlayAsked(context)) {
            start()
            return
        }
        Prefs.setOverlayAsked(context, true)
        androidx.appcompat.app.AlertDialog.Builder(context)
            .setTitle(R.string.overlay_perm_title)
            .setMessage(R.string.overlay_perm_body)
            .setPositiveButton(R.string.overlay_perm_allow) { _, _ ->
                try {
                    startActivity(
                        android.content.Intent(
                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            android.net.Uri.parse("package:" + context.packageName)
                        )
                    )
                } catch (t: Throwable) {
                    start()
                }
            }
            .setNegativeButton(R.string.overlay_perm_skip) { _, _ -> start() }
            .show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private fun openCacheDetail() {
        try {
            startActivity(android.content.Intent(requireContext(), CacheDetailActivity::class.java))
        } catch (t: Throwable) {
            // Nothing to show; the row keeps its figure.
        }
    }

    /**
     * Draws the cache row for what we know right now. A missing figure always comes with the
     * reason in one short line; «غير متاح» is kept for a device that truly cannot measure.
     */
    private fun showCache(
        b: FragmentHomeBinding,
        context: android.content.Context,
        chosen: Set<String>,
        result: CacheSizes.Result?
    ) {
        val unit = getString(R.string.unit_gb)
        val snapshot = StorageInfo.read()
        val total = snapshot.totalBytes.coerceAtLeast(1L)
        fun pct(part: Long): String =
            " (" + Numbers.ltr(((part * 100) / total).toInt().coerceIn(0, 100).toString() + "%") + ")"
        val selectedLine = resources.getQuantityString(
            R.plurals.selected_apps, chosen.size, Numbers.ltr(chosen.size)
        )

        when (result?.state) {
            null -> {
                b.rowCacheValue.text = getString(R.string.cache_calculating)
                b.cacheHint.visibility = View.GONE
                b.storageRing.cacheFraction = 0f
                b.appsCount.text = selectedLine
            }
            CacheSizes.State.OK -> {
                b.rowCacheValue.text =
                    Numbers.size(result.bytes, getString(R.string.unit_mb), unit) + pct(result.bytes)
                b.cacheHint.visibility = View.GONE
                b.storageRing.cacheFraction = result.bytes.toFloat() / total
                b.appsCount.text = getString(
                    R.string.home_cache_card,
                    Numbers.gb(result.bytes),
                    unit,
                    resources.getQuantityString(
                        R.plurals.large_cache_apps, chosen.size, Numbers.ltr(chosen.size)
                    )
                )
            }
            CacheSizes.State.NO_ACCESS -> {
                b.rowCacheValue.text = getString(R.string.cache_value_not_measured)
                b.cacheHint.setText(R.string.cache_needs_access)
                b.cacheHint.visibility = View.VISIBLE
                b.cacheHint.setOnClickListener {
                    try {
                        startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS
                            )
                        )
                    } catch (t: Throwable) {
                        // No such screen on this build; the hint stays as an explanation.
                    }
                }
                b.storageRing.cacheFraction = 0f
                b.appsCount.text = selectedLine
            }
            CacheSizes.State.UNSUPPORTED -> {
                b.rowCacheValue.text = getString(R.string.cache_value_unavailable)
                b.cacheHint.setText(R.string.cache_unsupported)
                b.cacheHint.visibility = View.VISIBLE
                b.cacheHint.setOnClickListener(null)
                b.storageRing.cacheFraction = 0f
                b.appsCount.text = selectedLine
            }
            CacheSizes.State.NOTHING_SELECTED -> {
                b.rowCacheValue.text = getString(R.string.cache_none_selected)
                b.cacheHint.visibility = View.GONE
                b.storageRing.cacheFraction = 0f
                b.appsCount.text = selectedLine
            }
        }
    }
}
