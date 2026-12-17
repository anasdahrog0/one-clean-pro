package io.github.anasdahrog0.onecleanpro

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The matcher, pinned to the wording on his own phone (ColorOS 7, Arabic).
 * If one of these ever fails, the app is about to press the wrong button or none at all.
 */
class MatchRulesTest {

    @Test
    fun clearCacheButtonMatches() {
        assertTrue(MatchRules.matchesClearCacheText("مسح التخزين المؤقت"))
        assertTrue(MatchRules.matchesClearCacheText("مسح ذاكرة التخزين المؤقت"))
        assertTrue(MatchRules.matchesClearCacheText("Clear cache"))
        assertTrue(MatchRules.matchesClearCacheText("  مسح التخزين المؤقت  "))
    }

    @Test
    fun dataButtonNeverMatches() {
        assertFalse(MatchRules.matchesClearCacheText("مسح البيانات"))
        assertFalse(MatchRules.matchesClearCacheText("مسح التخزين"))
        assertFalse(MatchRules.matchesClearCacheText("Clear data"))
        assertFalse(MatchRules.matchesClearCacheText("ذاكرة التخزين المؤقت"))
        assertFalse(MatchRules.matchesClearCacheText(""))
    }

    @Test
    fun denyListRefusesEverythingThatCouldWipeData() {
        for (label in MatchRules.DENY_TEXTS) {
            assertTrue("should be refused: $label", MatchRules.isForbidden(label))
        }
        assertTrue(MatchRules.isForbidden("مسح جميع البيانات"))
        assertTrue(MatchRules.isForbidden("Clear all app data"))
        assertFalse(MatchRules.isForbidden("مسح التخزين المؤقت"))
        assertFalse(MatchRules.isForbidden("Clear cache"))
    }

    @Test
    fun everyAllowedTextMatchesItself() {
        for (text in MatchRules.CLEAR_CACHE_TEXTS) {
            assertTrue("allowed text does not match: $text", MatchRules.matchesClearCacheText(text))
        }
    }

    @Test
    fun noDeniedTextIsEverAButton() {
        for (text in MatchRules.DENY_TEXTS) {
            assertFalse("denied text matched as a button: $text", MatchRules.matchesClearCacheText(text))
        }
    }

    @Test
    fun storageRowAndPageTitle() {
        assertTrue(MatchRules.isStorageRow("التخزين"))
        assertTrue(MatchRules.isStorageRow("Storage"))
        assertTrue(MatchRules.isLooseStorageRow("مساحة التخزين والكاش"))
        assertFalse(MatchRules.isStorageRow("مسح البيانات"))
    }

    /**
     * His OPPO F7 app info page, from the screenshot he sent on 2026-12-11:
     * the row that opens the storage page is «استخدام سعة التخزين» with «٢٢٨ ميجابايت»
     * as a subtitle, and the row under it is «تفاصيل استخدام البيانات».
     */
    @Test
    fun colorosAppInfoStorageRow() {
        assertTrue(MatchRules.isStorageRow("استخدام سعة التخزين"))
        assertTrue(MatchRules.isStorageRow("استخدام سعة التخزين ٢٢٨ ميجابايت"))
        assertFalse(MatchRules.isStorageRow("تفاصيل استخدام البيانات"))
        assertFalse(MatchRules.isStorageRow("إدارة التنبيهات"))
        assertFalse(MatchRules.isStorageRow("فرض الإيقاف"))
    }

    /**
     * The trap that stalled 1.1.0: the app info row and the storage page title are the
     * same words, so only the cache section may count as "we are on the storage page".
     */
    @Test
    fun appInfoPageIsNotMistakenForTheStoragePage() {
        assertFalse(MatchRules.isStoragePageMarker("استخدام سعة التخزين"))
        assertFalse(MatchRules.isStoragePageMarker("تفاصيل استخدام البيانات"))
        assertFalse(MatchRules.isStoragePageMarker("فرض الإيقاف"))
        assertTrue(MatchRules.isStoragePageMarker("ذاكرة التخزين المؤقت"))
        assertTrue(MatchRules.isStoragePageMarker("مسح البيانات"))
    }

    @Test
    fun colorosStorageRowVariantsAreRecognised() {
        assertTrue(MatchRules.isStorageRow("مساحة التخزين والذاكرة"))
        assertTrue(MatchRules.isStorageRow("الذاكرة والتخزين"))
        assertTrue(MatchRules.isStorageRow("التخزين والبيانات"))
        assertTrue(MatchRules.isStorageRow("App storage"))
    }

    @Test
    fun cacheLabelAndConfirmation() {
        assertTrue(MatchRules.isCacheLabel("ذاكرة التخزين المؤقت"))
        assertTrue(MatchRules.isPositive("موافق"))
        assertTrue(MatchRules.isPositive("OK"))
        assertFalse(MatchRules.isPositive("إلغاء"))
        assertTrue(MatchRules.mentionsCache("مسح ذاكرة التخزين المؤقت؟"))
        assertFalse(MatchRules.mentionsCache("مسح البيانات"))
    }
}
