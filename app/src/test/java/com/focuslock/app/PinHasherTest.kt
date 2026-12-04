package com.focuslock.app

import com.focuslock.app.security.PinHasher
import com.focuslock.app.security.PinManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun validPinFormats() {
        assertTrue(PinHasher.isValidPin("4821"))
        assertTrue(PinHasher.isValidPin("482193"))
        assertFalse(PinHasher.isValidPin("123"))
        assertFalse(PinHasher.isValidPin("1234567"))
        assertFalse(PinHasher.isValidPin("12a4"))
        assertFalse(PinHasher.isValidPin(""))
    }

    @Test
    fun weakPinsAreDetected() {
        assertTrue(PinHasher.isWeak("1111"))
        assertTrue(PinHasher.isWeak("1234"))
        assertTrue(PinHasher.isWeak("987654"))
        assertFalse(PinHasher.isWeak("4821"))
        assertFalse(PinHasher.isWeak("1357"))
    }

    @Test
    fun hashVerifiesOnlyTheRightPin() {
        val encoded = PinHasher.hash("4821", iterations = 1_000)
        assertTrue(PinHasher.verify("4821", encoded))
        assertFalse(PinHasher.verify("4822", encoded))
        assertFalse(PinHasher.verify("48210", encoded))
    }

    @Test
    fun hashIsSaltedAndNeverContainsThePin() {
        val a = PinHasher.hash("4821", iterations = 1_000)
        val b = PinHasher.hash("4821", iterations = 1_000)
        assertNotEquals(a, b)
        assertFalse(a.contains("4821"))
    }

    @Test
    fun corruptedHashFailsClosed() {
        assertFalse(PinHasher.verify("4821", "garbage"))
        assertFalse(PinHasher.verify("4821", "v1:abc:###:###"))
        assertFalse(PinHasher.verify("4821", "v2:1000:AAAA:AAAA"))
    }

    @Test
    fun lockoutGrowsAndIsCapped() {
        assertEquals(30_000L, PinManager.lockoutDuration(5))
        assertEquals(60_000L, PinManager.lockoutDuration(6))
        assertEquals(120_000L, PinManager.lockoutDuration(7))
        assertEquals(15 * 60_000L, PinManager.lockoutDuration(50))
    }
}
