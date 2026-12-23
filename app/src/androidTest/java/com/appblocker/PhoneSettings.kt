package com.appblocker

import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue

/** What a test may change about the phone itself. Everything here is put back afterwards. */
internal object PhoneSettings {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private fun hours(): String? =
        Settings.System.getString(instrumentation.targetContext.contentResolver, Settings.System.TIME_12_24)

    private fun setHours(value: String?) {
        if (value == null) shell("settings delete system time_12_24") else shell("settings put system time_12_24 $value")
        await("the phone's 24-hour switch to say $value") { hours() == value }
    }

    /** Runs [block] with the 24-hour switch on "24", on "12", or never touched (null). */
    fun withHours(value: String?, block: () -> Unit) {
        val before = hours()
        try {
            setHours(value)
            block()
        } finally {
            setHours(before)
        }
    }

    /** Settings and languages reach an app a moment after they are changed. */
    fun await(what: String, true_: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!true_()) {
            assertTrue("waited ten seconds for $what", System.nanoTime() < end)
            Thread.sleep(50)
        }
    }
}
