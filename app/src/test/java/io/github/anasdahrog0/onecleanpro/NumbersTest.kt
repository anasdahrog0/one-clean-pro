package io.github.anasdahrog0.onecleanpro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bidi fix: every figure is Western digits inside an LTR isolate. */
class NumbersTest {

    private val gb = 1024L * 1024L * 1024L

    @Test
    fun gbIsWesternDigitsInsideAnIsolate() {
        val text = Numbers.gb(128L * gb)
        assertTrue(text.startsWith("\u2066") && text.endsWith("\u2069"))
        val inner = text.substring(1, text.length - 1)
        assertEquals("128.0", inner)
        assertTrue("must stay Western digits", inner.all { it in "0123456789." })
    }

    @Test
    fun smallValuesGetTwoDecimals() {
        assertEquals("\u20660.75\u2069", Numbers.gb((gb * 3) / 4))
    }

    @Test
    fun integersAreIsolated() {
        assertEquals("\u206612\u2069", Numbers.ltr(12))
        assertTrue(Numbers.ltr("4 من 12").startsWith("\u2066"))
    }
}
