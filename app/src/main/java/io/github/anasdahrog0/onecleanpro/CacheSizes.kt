package io.github.anasdahrog0.onecleanpro

import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.storage.StorageManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Per-app cache size, measured for real.
 *
 * Android only hands these numbers to an app the user has given "usage access" to, so the
 * measurement runs on a worker thread, reports why it could not measure when it could not, and
 * never blocks a screen. It reads sizes only: no app content, no usage history.
 */
object CacheSizes {

    /** Test seam: lets the renderer show the screens as they look with the permission. */
    @Volatile
    var overrideForTests: Map<String, Long>? = null

    enum class State { OK, NO_ACCESS, UNSUPPORTED, NOTHING_SELECTED }

    /** state tells the screen what to say; bytes is only meaningful when state is OK. */
    data class Result(val state: State, val bytes: Long, val apps: Int)

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "oneclean-cache-sizes").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val lastMeasure = AtomicInteger(0)
    private val sizes = java.util.Collections.synchronizedMap(HashMap<String, Long>())

    /** True when this Android can measure at all. API 26+ always can; kept honest anyway. */
    fun supported(context: Context): Boolean =
        context.getSystemService(Context.STORAGE_STATS_SERVICE) is StorageStatsManager

    /**
     * Whether usage access is really there. Reading the app-op alone is unreliable on some skins
     * (ColorOS answers "default" even after the grant), and querying our own package always
     * succeeds, so the only honest test is a real query on a package we do not own.
     */
    fun available(context: Context): Boolean {
        if (overrideForTests != null) return true
        val sm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            ?: return false
        val probe = probePackage(context)
        if (probe != null) {
            try {
                sm.queryStatsForPackage(StorageManager.UUID_DEFAULT, probe, Process.myUserHandle())
                return true
            } catch (denied: SecurityException) {
                return false
            } catch (t: Throwable) {
                // Package unknown to the stats service: fall through to the app-op check.
            }
        }
        return opAllowed(context)
    }

    /** A package we do not own, used to prove access. The settings app is always installed. */
    private fun probePackage(context: Context): String? {
        val candidates = listOf("com.android.settings", "android", "com.google.android.gms")
        val pm = context.packageManager
        for (pkg in candidates) {
            try {
                pm.getApplicationInfo(pkg, 0)
                return pkg
            } catch (t: Throwable) {
                // try the next one
            }
        }
        return null
    }

    private fun opAllowed(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return try {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
                AppOpsManager.MODE_ALLOWED
        } catch (t: Throwable) {
            false
        }
    }

    /**
     * Cache bytes of one package. Asks by package first, then by uid, because a few OEM builds
     * answer the package query with zeros while the uid query is correct.
     */
    private fun measureOne(
        context: Context,
        sm: StorageStatsManager,
        pkg: String
    ): Long? {
        val user = Process.myUserHandle()
        try {
            val stats = sm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, user)
            if (stats.cacheBytes > 0L) return stats.cacheBytes
        } catch (denied: SecurityException) {
            throw denied
        } catch (t: Throwable) {
            CleanRun.log("cache: package query failed for $pkg: ${t.message}")
        }
        return try {
            val uid = context.packageManager.getApplicationInfo(pkg, 0).uid
            val byUid = sm.queryStatsForUid(StorageManager.UUID_DEFAULT, uid).cacheBytes
            if (byUid > 0L) byUid else null
        } catch (denied: SecurityException) {
            throw denied
        } catch (t: Throwable) {
            CleanRun.log("cache: uid query failed for $pkg: ${t.message}")
            null
        }
    }

    fun bytes(context: Context, pkg: String): Long? {
        overrideForTests?.let { return it[pkg] }
        if (!available(context)) return null
        val sm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager ?: return null
        return try {
            val value = measureOne(context, sm, pkg)
            if (value != null) sizes[pkg] = value
            value ?: sizes[pkg]
        } catch (t: Throwable) {
            sizes[pkg]
        }
    }

    /**
     * Total cache of [pkgs], measured off the main thread. Each package is counted once, even if
     * the list contains duplicates. Only the newest call delivers: a slow older run cannot
     * overwrite a newer answer.
     */
    fun measure(context: Context, pkgs: Collection<String>, onResult: (Result) -> Unit) {
        val ticket = lastMeasure.incrementAndGet()
        val app = context.applicationContext
        val unique = pkgs.toSet()
        overrideForTests?.let { fake ->
            val sum = unique.sumOf { fake[it] ?: 0L }
            main.post { if (ticket == lastMeasure.get()) onResult(Result(State.OK, sum, unique.count { fake.containsKey(it) })) }
            return
        }
        executor.execute {
            val result = try {
                when {
                    !supported(app) -> Result(State.UNSUPPORTED, 0L, 0)
                    !available(app) -> Result(State.NO_ACCESS, 0L, 0)
                    unique.isEmpty() -> Result(State.NOTHING_SELECTED, 0L, 0)
                    else -> {
                        val sm = app.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                        var sum = 0L
                        var counted = 0
                        var refused = 0
                        for (pkg in unique) {
                            try {
                                val value = measureOne(app, sm, pkg)
                                CleanRun.log("cache: " + pkg + " = " + Numbers.ltr((value ?: 0L).toString()) + " bytes")
                                if (value != null && value > 0L) {
                                    sizes[pkg] = value
                                    sum += value
                                    counted++
                                }
                            } catch (denied: SecurityException) {
                                refused++
                            } catch (t: Throwable) {
                                // One unreadable app must not blank the whole figure.
                            }
                        }
                        if (refused > 0 && refused == unique.size) Result(State.NO_ACCESS, 0L, 0)
                        else Result(State.OK, sum, counted)
                    }
                }
            } catch (t: Throwable) {
                Result(State.UNSUPPORTED, 0L, 0)
            }
            main.post { if (ticket == lastMeasure.get()) onResult(result) }
        }
    }

    /** Total cache of the given packages, or null when the permission is missing. Blocking. */
    fun total(context: Context, pkgs: Collection<String>): Long? {
        if (!available(context)) return null
        var sum = 0L
        var any = false
        for (pkg in pkgs.toSet()) {
            val bytes = bytes(context, pkg) ?: continue
            sum += bytes
            any = true
        }
        return if (any) sum else null
    }

    /**
     * Cache of every package in [pkgs], off the main thread, as a map of package to bytes.
     * Packages with no cache are left out; the newest call wins.
     */
    fun measureEach(context: Context, pkgs: Collection<String>, onResult: (State, Map<String, Long>) -> Unit) {
        val ticket = lastMeasure.incrementAndGet()
        val app = context.applicationContext
        val unique = pkgs.toSet()
        overrideForTests?.let { fake ->
            val map = unique.mapNotNull { pkg -> fake[pkg]?.takeIf { it > 0L }?.let { pkg to it } }.toMap()
            main.post { if (ticket == lastMeasure.get()) onResult(State.OK, map) }
            return
        }
        executor.execute {
            var state = State.OK
            val map = LinkedHashMap<String, Long>()
            try {
                when {
                    !supported(app) -> state = State.UNSUPPORTED
                    !available(app) -> state = State.NO_ACCESS
                    else -> {
                        val sm = app.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                        var refused = 0
                        for (pkg in unique) {
                            try {
                                val value = measureOne(app, sm, pkg)
                                CleanRun.log("cache: " + pkg + " = " + Numbers.ltr((value ?: 0L).toString()) + " bytes")
                                if (value != null && value > 0L) {
                                    sizes[pkg] = value
                                    map[pkg] = value
                                }
                            } catch (denied: SecurityException) {
                                refused++
                            } catch (t: Throwable) {
                                // One unreadable app must not blank the whole list.
                            }
                        }
                        if (refused > 0 && refused == unique.size) state = State.NO_ACCESS
                    }
                }
            } catch (t: Throwable) {
                state = State.UNSUPPORTED
            }
            main.post { if (ticket == lastMeasure.get()) onResult(state, map) }
        }
    }
}
