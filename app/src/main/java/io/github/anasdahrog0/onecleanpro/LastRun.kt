package io.github.anasdahrog0.onecleanpro

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class RunRecord(
    val at: Long,
    val total: Int,
    val cleared: Int,
    val dry: Boolean,
    val status: Int,
    val log: List<String>
)

/** The last run, kept on the device so the settings screen can show it later. */
object LastRun {

    private const val FILE = "onecleanpro"
    private const val KEY = "last_run"

    fun save(context: Context, record: RunRecord) {
        val json = JSONObject()
            .put("at", record.at)
            .put("total", record.total)
            .put("cleared", record.cleared)
            .put("dry", record.dry)
            .put("status", record.status)
            .put("log", JSONArray(record.log))
        context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit { putString(KEY, json.toString()) }
    }

    fun load(context: Context): RunRecord? {
        val raw = context.applicationContext
            .getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return null
        return try {
            val json = JSONObject(raw)
            val array = json.optJSONArray("log") ?: JSONArray()
            val lines = ArrayList<String>(array.length())
            for (i in 0 until array.length()) lines.add(array.optString(i))
            RunRecord(
                at = json.optLong("at"),
                total = json.optInt("total"),
                cleared = json.optInt("cleared"),
                dry = json.optBoolean("dry"),
                status = json.optInt("status"),
                log = lines
            )
        } catch (t: Throwable) {
            null
        }
    }
}
