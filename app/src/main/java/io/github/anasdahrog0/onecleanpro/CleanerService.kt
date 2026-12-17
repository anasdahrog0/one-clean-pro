package io.github.anasdahrog0.onecleanpro

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale

/**
 * The only thing this service does: while a run is active, it walks the system
 * Settings app pages and presses the system's own "Clear cache" button.
 *
 * It never reads other apps' content, never types, and does nothing at all unless
 * a run was started from the app.
 */
class CleanerService : AccessibilityService() {

    companion object {
        const val TAG = "OneCleanPro"

        @Volatile
        var instance: CleanerService? = null
            private set

    }

    private enum class Phase { IDLE, APP_DETAILS, STORAGE, CONFIRM, NEXT }

    private val handler = Handler(Looper.getMainLooper())

    private var phase = Phase.IDLE
    private var phaseSince = 0L
    private var runSince = 0L
    private var queue: List<Target> = emptyList()
    private var index = 0
    private var stopRequested = false
    private var tickScheduled = false
    private var confirmSeq = 0

    private var phaseTimeoutMs = 9_000L
    private var confirmWindowMs = 1_600L
    private var tickDebounceMs = 220L
    private var nextAppDelayMs = 550L
    private var extendedForThisApp = false
    private var appStartedAt = 0L
    private val maxRunMs = 8 * 60 * 1000L

    private val tickRunnable = Runnable {
        tickScheduled = false
        tick()
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        CleanRun.log("service ready")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        // The service can go away mid-run (accessibility switched off, or the system kills it).
        // Without this the pill would sit on screen over everything with no run behind it.
        if (CleanRun.status == CleanRun.STATUS_RUNNING) {
            CleanRun.log("service destroyed mid-run: stopping the run")
            CleanRun.status = CleanRun.STATUS_STOPPED
            LastRun.save(
                this,
                RunRecord(
                    at = System.currentTimeMillis(),
                    total = CleanRun.total,
                    cleared = CleanRun.cleared,
                    dry = CleanRun.dryRun,
                    status = CleanRun.STATUS_STOPPED,
                    log = CleanRun.logSnapshot()
                )
            )
        }
        RunOverlay.hide()
        if (instance === this) instance = null
        CleanRun.log("service gone")
        super.onDestroy()
    }

    override fun onInterrupt() {
        // Nothing to interrupt: the run loop is driven by the app. Make sure no pill is left behind.
        RunOverlay.hideIfIdle()
    }

    // ------------------------------------------------------------------- control

    fun start(targets: List<Target>, dry: Boolean) {
        handler.removeCallbacksAndMessages(null)
        queue = targets
        index = 0
        stopRequested = false
        confirmSeq++
        runSince = SystemClock.uptimeMillis()
        phaseTimeoutMs = 9_000L
        confirmWindowMs = 1_600L
        tickDebounceMs = 220L
        nextAppDelayMs = 550L
        CleanRun.begin(targets.size, dry)
        CleanRun.log("run started: ${targets.size} apps, dry=$dry")
        RunOverlay.show(this) { requestStop() }
        openCurrent()
    }

    fun requestStop() {
        if (CleanRun.status != CleanRun.STATUS_RUNNING) return
        stopRequested = true
        CleanRun.log("stop requested by user")
        finish(CleanRun.STATUS_STOPPED)
    }

    // -------------------------------------------------------------------- events

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (CleanRun.status != CleanRun.STATUS_RUNNING) return
        val pkg = e.packageName?.toString() ?: return
        if (!looksLikeSettings(pkg)) return
        scheduleTick(tickDebounceMs)
    }

    private fun looksLikeSettings(pkg: String): Boolean =
        pkg.lowercase(Locale.US).contains("settings")

    private fun scheduleTick(delayMs: Long) {
        handler.removeCallbacks(tickRunnable)
        tickScheduled = true
        handler.postDelayed(tickRunnable, delayMs)
    }

    // ------------------------------------------------------------------ run loop

    private fun setPhase(next: Phase) {
        phase = next
        phaseSince = SystemClock.uptimeMillis()
    }

    private fun openCurrent() {
        if (stopRequested) {
            finish(CleanRun.STATUS_STOPPED)
            return
        }
        if (index >= queue.size) {
            finish(CleanRun.STATUS_DONE)
            return
        }
        val target = queue[index]
        CleanRun.currentIndex = index
        CleanRun.currentLabel = target.label
        RunOverlay.update(index, queue.size)
        CleanRun.setState(target.pkg, CleanRun.STATE_CURRENT)
        CleanRun.phase = getString(R.string.phase_opening)
        extendedForThisApp = false
        appStartedAt = SystemClock.uptimeMillis()
        setPhase(Phase.APP_DETAILS)
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", target.pkg, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
            CleanRun.log("opened settings for ${target.label} (${target.pkg})")
        } catch (t: Throwable) {
            CleanRun.log("could not open settings for ${target.pkg}: ${t.message}")
            CleanRun.setState(target.pkg, CleanRun.STATE_SKIPPED)
            CleanRun.skipped++
            nextApp()
        }
    }

    private fun tick() {
        if (CleanRun.status != CleanRun.STATUS_RUNNING) return
        val now = SystemClock.uptimeMillis()
        if (now - runSince > maxRunMs) {
            CleanRun.log("watchdog: run went past $maxRunMs ms, stopping")
            finish(CleanRun.STATUS_FAILED)
            return
        }
        if (now - phaseSince > phaseTimeoutMs) {
            onPhaseTimeout()
            return
        }
        val root = rootInActiveWindow ?: return
        try {
            when (phase) {
                Phase.APP_DETAILS -> if (onStoragePage(root)) setPhase(Phase.STORAGE) else stepAppDetails(root)
                Phase.STORAGE -> stepStorage(root)
                Phase.CONFIRM -> stepConfirm(root)
                else -> Unit
            }
        } catch (t: Throwable) {
            CleanRun.log("error while reading the screen: ${t.message}")
            finish(CleanRun.STATUS_FAILED)
        }
    }

    private fun stepAppDetails(root: AccessibilityNodeInfo) {
        // A few builds put the clear button straight on the app info page.
        val direct = findClearCacheButton(root)
        if (direct != null) {
            onClearButton(direct)
            return
        }
        CleanRun.phase = getString(R.string.phase_finding_storage)
        val storage = findStorageEntry(root)
        if (storage != null) {
            CleanRun.phase = getString(R.string.phase_finding_button)
            val ok = tapNode(storage)
            CleanRun.log("storage row ${if (ok) "tapped" else "found but not tappable"}: ${describe(storage)}")
            if (ok) setPhase(Phase.STORAGE)
        }
    }

    private fun stepStorage(root: AccessibilityNodeInfo) {
        val button = findClearCacheButton(root) ?: return
        onClearButton(button)
    }

    private fun onClearButton(button: AccessibilityNodeInfo) {
        val label = describe(button)
        if (CleanRun.dryRun) {
            CleanRun.phase = getString(R.string.phase_dry_found)
            CleanRun.log("dry run: found $label on ${queue.getOrNull(index)?.pkg}, not pressing")
            CleanRun.cleared++
            nextApp()
            return
        }
        CleanRun.phase = getString(R.string.phase_tapping)
        val ok = tapNode(button)
        CleanRun.log("clear button ${if (ok) "tapped" else "NOT tappable"}: $label")
        if (!ok) {
            queue.getOrNull(index)?.let { CleanRun.setState(it.pkg, CleanRun.STATE_SKIPPED) }
            CleanRun.skipped++
            nextApp()
            return
        }
        setPhase(Phase.CONFIRM)
        scheduleConfirmTimeout()
    }

    private fun scheduleConfirmTimeout() {
        val seq = ++confirmSeq
        handler.postDelayed({
            if (seq == confirmSeq && CleanRun.status == CleanRun.STATUS_RUNNING && phase == Phase.CONFIRM) {
                CleanRun.log("no confirmation dialog appeared")
                concludeClear()
            }
        }, confirmWindowMs)
    }

    private fun stepConfirm(root: AccessibilityNodeInfo) {
        val positive = findDialogPositive(root) ?: return
        val ok = tapNode(positive)
        CleanRun.log("confirmation ${if (ok) "tapped" else "not tappable"}: ${describe(positive)}")
        if (ok) {
            confirmSeq++
            concludeClear()
        }
    }

    private fun concludeClear() {
        val target = queue.getOrNull(index)
        target?.let {
            CleanRun.setState(it.pkg, CleanRun.STATE_DONE)
            if (!CleanRun.dryRun) CleanHistory.mark(this, it.pkg)
        }
        CleanRun.cleared++
        val took = if (appStartedAt > 0L) SystemClock.uptimeMillis() - appStartedAt else 0L
        CleanRun.log("cleared ${target?.label} in $took ms (${index + 1}/${queue.size})")
        nextApp()
    }

    private fun nextApp() {
        index++
        CleanRun.currentIndex = index
        CleanRun.phase = getString(R.string.phase_next)
        setPhase(Phase.NEXT)
        handler.postDelayed({ openCurrent() }, nextAppDelayMs)
    }

    private fun onPhaseTimeout() {
        val target = queue.getOrNull(index)
        CleanRun.log("timeout in $phase for ${target?.pkg}")
        rootInActiveWindow?.let { root ->
            // One screen text per line: this is the dump he copies back to me, and a
            // single joined line reorders itself confusingly in Arabic.
            for (text in dumpTexts(root).take(12)) {
                CleanRun.log("visible: " + Numbers.ltr(text))
            }
        }
        when (phase) {
            Phase.CONFIRM -> concludeClear()
            else -> {
                target?.let { CleanRun.setState(it.pkg, CleanRun.STATE_SKIPPED) }
                CleanRun.skipped++
                nextApp()
            }
        }
    }

    private fun finish(status: Int) {
        handler.removeCallbacksAndMessages(null)
        RunOverlay.hide()
        phase = Phase.IDLE
        confirmSeq++
        CleanRun.status = status
        CleanRun.phase = ""
        CleanRun.log("run ended: status=$status cleared=${CleanRun.cleared} skipped=${CleanRun.skipped}")
        LastRun.save(
            this,
            RunRecord(
                at = System.currentTimeMillis(),
                total = CleanRun.total,
                cleared = CleanRun.cleared,
                dry = CleanRun.dryRun,
                status = status,
                log = CleanRun.logSnapshot()
            )
        )
        returnToApp()
    }

    private fun returnToApp() {
        try {
            val intent = Intent(this, RunActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK
                        or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        or Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                .putExtra(RunActivity.EXTRA_SHOW_RESULT, true)
            startActivity(intent)
        } catch (t: Throwable) {
            CleanRun.log("could not bring the app back: ${t.message}")
        }
    }

    // ------------------------------------------------------------- node matching

    private fun labelOf(node: AccessibilityNodeInfo): String {
        node.text?.toString()?.let { if (it.isNotBlank()) return it.trim() }
        node.contentDescription?.toString()?.let { if (it.isNotBlank()) return it.trim() }
        node.hintText?.toString()?.let { if (it.isNotBlank()) return it.trim() }
        return ""
    }

    private fun describe(node: AccessibilityNodeInfo): String {
        val label = labelOf(node)
        val id = node.viewIdResourceName
        return when {
            label.isNotEmpty() && id != null -> "'$label' [$id]"
            label.isNotEmpty() -> "'$label'"
            id != null -> "[$id]"
            else -> "(unlabelled ${node.className})"
        }
    }

    private fun walk(root: AccessibilityNodeInfo, visit: (AccessibilityNodeInfo) -> Boolean) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 3000) {
            val node = queue.removeFirst()
            visited++
            if (visit(node)) return
            for (i in 0 until node.childCount) {
                val child = try {
                    node.getChild(i)
                } catch (t: Throwable) {
                    null
                }
                if (child != null) queue.add(child)
            }
        }
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) return current
            current = current.parent
            depth++
        }
        return node
    }

    private fun tapNode(node: AccessibilityNodeInfo): Boolean {
        val target = clickableAncestor(node)
        if (target.isClickable && target.isEnabled) {
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        }
        if (node.isClickable && node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        return tapCenter(target)
    }

    private fun tapCenter(node: AccessibilityNodeInfo): Boolean {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return false
        val path = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 60L))
            .build()
        return try {
            dispatchGesture(gesture, null, null)
        } catch (t: Throwable) {
            false
        }
    }

    private fun findStorageEntry(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var exact: AccessibilityNodeInfo? = null
        var loose: AccessibilityNodeInfo? = null
        walk(root) { node ->
            val label = labelOf(node).lowercase(Locale.US)
            if (label.isEmpty() || !node.isEnabled) return@walk false
            if (MatchRules.isStorageRow(label)) {
                exact = node
                return@walk true
            }
            if (loose == null && MatchRules.isLooseStorageRow(label)) {
                loose = node
            }
            false
        }
        return exact ?: loose
    }

    private fun findClearCacheButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var byId: AccessibilityNodeInfo? = null
        var byText: AccessibilityNodeInfo? = null
        walk(root) { node ->
            if (byId != null || byText != null) return@walk true
            val label = labelOf(node)
            if (MatchRules.isForbidden(label)) return@walk false
            val id = node.viewIdResourceName?.lowercase(Locale.US) ?: ""
            if (id.contains("clear_data") || id.contains("clear_user_data") || id.contains("uninstall")) {
                return@walk false
            }
            if (id.contains("clear_cache")) {
                byId = node
                return@walk true
            }
            if (MatchRules.matchesClearCacheText(label)) {
                byText = node
                return@walk true
            }
            false
        }
        return byId ?: byText ?: findByStructure(root)
    }


    /**
     * Safety net for builds that rename the button: take the clickable thing that sits
     * directly under the "cache" section label. Anything that mentions data is refused.
     */
    private fun findByStructure(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val labelBounds = Rect()
        var haveLabel = false
        walk(root) { node ->
            val text = labelOf(node).trim().lowercase(Locale.US)
            if (MatchRules.isCacheLabel(text)) {
                node.getBoundsInScreen(labelBounds)
                haveLabel = true
                return@walk true
            }
            false
        }
        if (!haveLabel || labelBounds.height() <= 0) return null

        var best: AccessibilityNodeInfo? = null
        var bestGap = Int.MAX_VALUE
        walk(root) { node ->
            if (!node.isClickable || !node.isEnabled) return@walk false
            if (MatchRules.isForbidden(labelOf(node))) return@walk false
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.height() <= 0 || bounds.width() <= 0) return@walk false
            val gap = bounds.top - labelBounds.bottom
            val sameColumn = bounds.left <= labelBounds.right + 48 && bounds.right >= labelBounds.left - 48
            if (gap >= -8 && gap <= 320 && sameColumn && gap < bestGap) {
                bestGap = gap
                best = node
            }
            false
        }
        if (best != null) CleanRun.log("clear button found by position under the cache label")
        return best
    }


    /**
     * Are we on the storage page? Decided by the cache section, not by the title: his app
     * info page has a row labelled «استخدام سعة التخزين», the same words as that page's
     * title, and trusting the title is what made the run stall on the app info page.
     */
    private fun onStoragePage(root: AccessibilityNodeInfo): Boolean {
        var hit = false
        walk(root) { node ->
            if (MatchRules.isStoragePageMarker(labelOf(node))) {
                hit = true
                return@walk true
            }
            false
        }
        return hit
    }

    private fun findDialogPositive(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (!mentionsCache(root)) return null
        var found: AccessibilityNodeInfo? = null
        walk(root) { node ->
            val label = labelOf(node).lowercase(Locale.US)
            if (label.isNotEmpty() && node.isEnabled && MatchRules.isPositive(label)) {
                found = node
                return@walk true
            }
            false
        }
        return found
    }

    private fun mentionsCache(root: AccessibilityNodeInfo): Boolean {
        var hit = false
        walk(root) { node ->
            val label = labelOf(node).lowercase(Locale.US)
            if (MatchRules.mentionsCache(label)) {
                hit = true
                return@walk true
            }
            false
        }
        return hit
    }

    private fun dumpTexts(root: AccessibilityNodeInfo): List<String> {
        val out = LinkedHashSet<String>()
        walk(root) { node ->
            val label = labelOf(node)
            if (label.isNotEmpty() && out.size < 25) out.add(label)
            false
        }
        return out.toList()
    }
}
