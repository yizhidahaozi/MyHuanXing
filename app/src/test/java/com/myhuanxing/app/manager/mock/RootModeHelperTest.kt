package com.myhuanxing.app.manager.mock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootModeHelperTest {

    @Test
    fun upperCaseUidAllowIsRecognized() {
        // Real-world `cmd appops get` output captured from a user device (see run log).
        val output = "appops Uid mode: MOCK_LOCATION: allow\n" +
            "MOCK_LOCATION: allow; time=+1m59s881ms ago; rejectTime=+3d7h22m26s745ms ago"
        assertTrue(RootModeHelper.isMockLocationAllowed(output))
    }

    @Test
    fun packageAllowWithoutUidModeIsRecognized() {
        val output = "MOCK_LOCATION: allow; time=+5m00s000ms ago"
        assertTrue(RootModeHelper.isMockLocationAllowed(output))
    }

    @Test
    fun lowerCaseLegacyFormatStillWorks() {
        val output = "Uid mode: mock_location: allow\nmock_location: allow; time=+1s000ms ago"
        assertTrue(RootModeHelper.isMockLocationAllowed(output))
    }

    @Test
    fun uidIgnoreOverridesPackageAllow() {
        val output = "Uid mode: MOCK_LOCATION: ignore\nMOCK_LOCATION: allow; time=+1s000ms ago"
        assertFalse(RootModeHelper.isMockLocationAllowed(output))
    }

    @Test
    fun uidErroredMeansNotAllowed() {
        val output = "Uid mode: MOCK_LOCATION: errored\nMOCK_LOCATION: allow"
        assertFalse(RootModeHelper.isMockLocationAllowed(output))
    }

    @Test
    fun missingMockLocationLineIsNotAllowed() {
        assertFalse(RootModeHelper.isMockLocationAllowed(""))
        assertFalse(RootModeHelper.isMockLocationAllowed("COARSE_LOCATION: allow"))
    }
}
