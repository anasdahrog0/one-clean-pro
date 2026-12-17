package io.github.anasdahrog0.onecleanpro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RunQueueTest {

    private val installed = setOf("com.whatsapp", "com.instagram.android", "com.google.android.gm")

    @Test
    fun keepsOnlyInstalledAndChosen() {
        val chosen = setOf("com.whatsapp", "com.gone.app")
        assertEquals(setOf("com.whatsapp"), RunQueue.choose(chosen, installed, emptySet()))
    }

    @Test
    fun neverIncludesAnExcludedApp() {
        val chosen = setOf("com.whatsapp", "com.instagram.android")
        assertEquals(
            setOf("com.instagram.android"),
            RunQueue.choose(chosen, installed, setOf("com.whatsapp"))
        )
    }

    @Test
    fun everythingExcludedLeavesNothingToRun() {
        assertTrue(RunQueue.choose(installed, installed, installed).isEmpty())
    }

}
