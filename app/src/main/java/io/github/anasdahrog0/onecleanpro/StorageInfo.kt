package io.github.anasdahrog0.onecleanpro

import android.os.Environment
import android.os.StatFs

/** Free and total space of the data partition, the same numbers Settings shows. */
object StorageInfo {

    data class Snapshot(val freeBytes: Long, val totalBytes: Long) {
        val usedFraction: Float
            get() = if (totalBytes <= 0L) 0f else ((totalBytes - freeBytes).toDouble() / totalBytes).toFloat()
    }

    /**
     * Test seam: the renderer used to check the screens has no real partition, so it
     * sets a realistic figure here. Null on a phone, where StatFs answers for real.
     */
    @Volatile
    var overrideForTests: Snapshot? = null

    fun read(): Snapshot = overrideForTests ?: try {
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        Snapshot(stat.availableBytes, stat.totalBytes)
    } catch (t: Throwable) {
        Snapshot(0L, 0L)
    }

}
