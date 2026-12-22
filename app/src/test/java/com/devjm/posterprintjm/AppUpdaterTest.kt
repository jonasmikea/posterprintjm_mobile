package com.devjm.posterprintjm

import com.devjm.posterprintjm.updater.AppUpdater
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppUpdaterTest {

    @Test
    fun versionComparisonWorksByCodeAndSemver() {
        assertTrue(AppUpdater.isNewerVersion("1.1.0", 2, "1.0.0", 1))
        assertFalse(AppUpdater.isNewerVersion("1.0.0", 1, "1.0.0", 1))
        assertFalse(AppUpdater.isNewerVersion("0.9.5", 0, "1.0.0", 1))
        assertTrue(AppUpdater.isNewerVersion("1.0.1", 0, "1.0.0", 1))
    }

    @Test
    fun sha256VerificationDetectsMatchAndMismatch() {
        val tmp = File.createTempFile("posterprintjm_test_", ".bin")
        try {
            tmp.writeBytes("posterprintjm-android-test".toByteArray())
            val digest = AppUpdater.computeSha256(tmp)
            assertTrue(AppUpdater.verifySha256(tmp, digest))
            assertFalse(AppUpdater.verifySha256(tmp, "0".repeat(64)))
        } finally {
            tmp.delete()
        }
    }
}
