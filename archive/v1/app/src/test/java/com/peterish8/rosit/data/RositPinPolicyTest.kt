package com.peterish8.rosit.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RositPinPolicyTest {
    @Test fun acceptsOnlyFourToSixAsciiDigits() {
        listOf("0173", "01734", "017345").forEach { assertTrue(validRositPin(it)) }
        listOf("173", "0173456", "17ab", "1 73", "１２３４").forEach { assertFalse(validRositPin(it)) }
    }

    @Test fun backsOffAfterFiveAttemptsAndCapsTheDelay() {
        assertEquals(0L, cooldownMillis(4))
        assertEquals(30_000L, cooldownMillis(5))
        assertEquals(60_000L, cooldownMillis(6))
        assertEquals(900_000L, cooldownMillis(10))
        assertEquals(900_000L, cooldownMillis(100))
    }

    @Test fun newAndMigratedPreferencesRequireExplicitScreenshotConsent() {
        assertFalse(RositPreferences().screenshotsAllowed)
        assertFalse(RositPreferences(appLockEnabled = true).screenshotsAllowed)
        assertFalse(RositPreferences(appLockEnabled = true).useRositPin)
        assertTrue(RositPreferences(screenshotsAllowed = true).screenshotsAllowed)
    }
}
