package com.appblocker

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Proves that a broken screen stops a release. Fails on purpose, and is gone again in the next commit. */
@RunWith(AndroidJUnit4::class)
class BrokenOnPurposeTest {

    /** What a clipped label looks like to the gate. Lands on phone 2. */
    @Test
    fun aWrongMeasure() {
        assertEquals("On purpose: the button is 40 px too low", 1600, 1640)
    }

    /** What an app that dies half-way looks like to it. Lands on phone 3. */
    @Test
    fun aCrashOfTheApp() {
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
