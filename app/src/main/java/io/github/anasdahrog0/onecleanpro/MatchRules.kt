package io.github.anasdahrog0.onecleanpro

import java.util.Locale

/**
 * Every word the app is willing to recognise on a system Settings screen lives here,
 * as plain strings and plain functions, so it can be unit tested without a device.
 *
 * The service does the walking and the tapping; this file only decides what a label
 * means. Adding a new word from a device log is a one-line change here.
 */
object MatchRules {

    /** Row labels that lead to the storage page, in AOSP and in Arabic Settings builds. */
    val STORAGE_EXACT = setOf(
        "storage",
        "storage & cache",
        "storage and cache",
        "التخزين",
        "التخزين وذاكرة التخزين المؤقت",
        "التخزين والذاكرة",
        "مساحة التخزين",
        "التخزين والكاش",
        "التخزين و الكاش",
        "مساحة التخزين والذاكرة",
        "الذاكرة والتخزين",
        "التخزين والبيانات",
        "app storage",
        "storage & data",
        // His ColorOS 7 app info page names the row exactly like the storage page title:
        // «استخدام سعة التخزين», with the size as a subtitle under it.
        "استخدام سعة التخزين",
        "استخدام التخزين"
    )

    /** The system button we are allowed to press. Nothing else is ever tapped. */
    val CLEAR_CACHE_TEXTS = listOf(
        // ColorOS 7 (OPPO), the build we have device evidence for:
        // section "ذاكرة التخزين المؤقت", button "مسح التخزين المؤقت"
        "مسح التخزين المؤقت",
        "حذف التخزين المؤقت",
        "تفريغ التخزين المؤقت",
        "مسح ذاكرة التخزين المؤقت",
        "مسح الكاش",
        "تفريغ ذاكرة التخزين المؤقت",
        "تنظيف ذاكرة التخزين المؤقت",
        "إفراغ ذاكرة التخزين المؤقت",
        "مسح الذاكرة المؤقتة",
        "حذف ذاكرة التخزين المؤقت",
        "clear cache",
        "clear cached data"
    )

    /** Never tapped, whatever else matches. These wipe app data, not cache. */
    val DENY_TEXTS = listOf(
        "مسح البيانات",
        "حذف البيانات",
        "مسح كل البيانات",
        "مسح التخزين",
        "حذف التخزين",
        "إلغاء التثبيت",
        "clear data",
        "clear storage",
        "clear all data",
        "uninstall"
    )

    /** Section label above the cache row on ColorOS and AOSP storage pages. */
    val CACHE_LABEL_TEXTS = listOf(
        "ذاكرة التخزين المؤقت",
        "التخزين المؤقت",
        "cache",
        "cached data"
    )

    /**
     * What actually identifies the storage page. A title is not enough: his app info page
     * carries a row labelled «استخدام سعة التخزين», the same words as the page title, so a
     * title check would think the run had already arrived and look for a button that is not
     * there. The cache section (or the data row beside it) only exists on the storage page.
     */
    val STORAGE_PAGE_MARKERS = listOf(
        "ذاكرة التخزين المؤقت",
        "التخزين المؤقت",
        "cached data",
        "مسح البيانات",
        "clear data"
    )

    /** Positive labels of a "clear cache?" confirmation, if the build shows one. */
    val POSITIVE_TEXTS = setOf(
        "ok",
        "clear",
        "yes",
        "مسح",
        "موافق",
        "حسنا",
        "حسنًا",
        "تأكيد",
        "نعم",
        "تفريغ",
        "إفراغ"
    )

    fun normalize(label: String): String = label.trim().lowercase(Locale.US)

    /**
     * The row on the app info page that opens the storage page. Prefix, not equality:
     * ColorOS puts the size ("٢٢٨ ميجابايت") in the same node as the label.
     */
    fun isStorageRow(label: String): Boolean {
        val text = normalize(label)
        if (text.isEmpty()) return false
        return STORAGE_EXACT.any { text == it || text.startsWith(it) }
    }

    /** A looser storage row, for builds that word it differently. */
    fun isLooseStorageRow(label: String): Boolean {
        val text = normalize(label)
        return text.startsWith("storage") || text.contains("التخزين")
    }

    /** True when this label is one of the cache-clearing buttons we are allowed to press. */
    fun matchesClearCacheText(label: String): Boolean {
        val text = normalize(label)
        if (text.isEmpty() || isForbidden(label)) return false
        return CLEAR_CACHE_TEXTS.any { text == it || text.startsWith(it) }
    }

    /** Nothing that could wipe app data may ever be tapped. */
    fun isForbidden(label: String): Boolean {
        val text = normalize(label)
        if (text.isEmpty()) return false
        // Anything that names the cache is safe, and "مسح التخزين" is a prefix of
        // "مسح التخزين المؤقت", so this check has to come first.
        if (text.contains("التخزين المؤقت") || text.contains("cache")) return false
        if (DENY_TEXTS.any { text == it || text.startsWith(it) }) return true
        return text.contains("البيانات") || text.contains("data")
    }

    /** The section label the clear button sits under. */
    fun isCacheLabel(label: String): Boolean {
        val text = normalize(label)
        return text.isNotEmpty() && CACHE_LABEL_TEXTS.any { text == it || text.startsWith(it) }
    }

    /** True only on the storage page, never on the app info page that leads to it. */
    fun isStoragePageMarker(label: String): Boolean {
        val text = normalize(label)
        if (text.isEmpty()) return false
        return STORAGE_PAGE_MARKERS.any { text == it || text.startsWith(it) }
    }

    fun isPositive(label: String): Boolean = normalize(label) in POSITIVE_TEXTS

    /** Does this screen talk about the cache at all? Guards the confirmation step. */
    fun mentionsCache(label: String): Boolean {
        val text = normalize(label)
        return text.contains("cache") || text.contains("كاش") ||
            text.contains("التخزين المؤقت") || text.contains("المؤقتة")
    }
}
