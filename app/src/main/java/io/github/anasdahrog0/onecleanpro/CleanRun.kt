package io.github.anasdahrog0.onecleanpro

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Target(val pkg: String, val label: String)

/**
 * The run state shared between the accessibility service (writer) and the progress
 * screen (reader). Plain fields on purpose: no coroutines, no extra libraries.
 */
object CleanRun {

    const val STATUS_IDLE = 0
    const val STATUS_RUNNING = 1
    const val STATUS_DONE = 2
    const val STATUS_STOPPED = 3
    const val STATUS_FAILED = 4

    const val STATE_QUEUED = "queued"
    const val STATE_CURRENT = "current"
    const val STATE_DONE = "done"
    const val STATE_SKIPPED = "skipped"

    private const val MAX_LINES = 60
    private val lock = Any()
    private val lines = ArrayList<String>()
    private val states = java.util.Collections.synchronizedMap(HashMap<String, String>())
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Volatile var status: Int = STATUS_IDLE
    @Volatile var dryRun: Boolean = false
    @Volatile var currentLabel: String = ""
    @Volatile var currentIndex: Int = 0
    @Volatile var total: Int = 0
    @Volatile var cleared: Int = 0
    @Volatile var skipped: Int = 0
    @Volatile var phase: String = ""

    fun begin(count: Int, dry: Boolean) {
        synchronized(lock) { lines.clear() }
        states.clear()
        status = STATUS_RUNNING
        dryRun = dry
        total = count
        currentIndex = 0
        currentLabel = ""
        cleared = 0
        skipped = 0
        phase = ""
    }

    fun log(line: String) {
        Log.i(CleanerService.TAG, line)
        val stamped = clock.format(Date()) + "  " + line
        synchronized(lock) {
            lines.add(stamped)
            while (lines.size > MAX_LINES) lines.removeAt(0)
        }
    }

    fun logSnapshot(): List<String> = synchronized(lock) { ArrayList(lines) }

    /** What happened to one app in the current (or last) run, for the ledger. */
    fun setState(pkg: String, state: String) {
        states[pkg] = state
    }

    fun stateOf(pkg: String): String = states[pkg] ?: STATE_QUEUED
}
