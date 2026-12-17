package io.github.anasdahrog0.onecleanpro

import java.util.Locale

/**
 * Every figure the app shows goes through here.
 *
 * Two rules, both needed in Arabic:
 *  - Western digits, formatted with Locale.US, so a number can never be shaped
 *    into Arabic-Indic digits and then reordered.
 *  - Each number is wrapped in a left-to-right isolate (U+2066 ... U+2069), so
 *    the bidi algorithm treats it as one fixed LTR object inside RTL text and
 *    can never flip its digits or move it to the other end of the line.
 */
object Numbers {

    private const val LRI = "\u2066"
    private const val PDI = "\u2069"

    fun ltr(value: String): String = LRI + value + PDI

    fun ltr(value: Int): String = ltr(value.toString())

    fun ltr(value: Long): String = ltr(value.toString())

    /** Bytes as a GB figure, isolated and ready to drop into a sentence. */
    fun gb(bytes: Long): String {
        val value = bytes / (1024.0 * 1024.0 * 1024.0)
        val text = if (value >= 10.0) {
            String.format(Locale.US, "%.1f", value)
        } else {
            String.format(Locale.US, "%.2f", value)
        }
        return ltr(text)
    }

    /** A cache size as people read it: MB under a gigabyte, GB above it. */
    fun size(bytes: Long, unitMb: String, unitGb: String): String {
        val mb = bytes / (1024.0 * 1024.0)
        // No isolate around the unit: an Arabic word inside an LTR isolate puts the
        // number on the wrong side. Plain text lets the paragraph direction place it.
        return if (mb < 1024.0) {
            String.format(Locale.US, "%.2f", mb) + " " + unitMb
        } else {
            String.format(Locale.US, "%.2f", mb / 1024.0) + " " + unitGb
        }
    }
}
