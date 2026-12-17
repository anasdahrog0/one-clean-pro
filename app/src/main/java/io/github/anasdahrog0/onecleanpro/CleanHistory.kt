package io.github.anasdahrog0.onecleanpro

import android.content.Context

/** When each app was last actually cleaned. Written only by a real run, never a dry run. */
object CleanHistory {

    private const val FILE = "onecleanpro_history"
    private const val PREFIX = "last_clean:"

    fun mark(context: Context, pkg: String) = markAt(context, pkg, System.currentTimeMillis())

    /** Same record with an explicit time, so a render can show "3 days ago". */
    fun markAt(context: Context, pkg: String, at: Long) {
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putLong(PREFIX + pkg, at)
            .apply()
    }

    fun lastAt(context: Context, pkg: String): Long? {
        val value = context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getLong(PREFIX + pkg, 0L)
        return if (value > 0L) value else null
    }
}
