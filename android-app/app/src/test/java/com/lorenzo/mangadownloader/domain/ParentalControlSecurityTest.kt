package com.lorenzo.mangadownloader.domain

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParentalControlSecurityTest {

    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    @Test
    fun lockout_startsAfterFreeAttempts_doublesAndCaps() {
        assertEquals(0L, parentalPinLockoutMillis(4))
        assertEquals(30_000L, parentalPinLockoutMillis(5))
        assertEquals(60_000L, parentalPinLockoutMillis(6))
        assertEquals(120_000L, parentalPinLockoutMillis(7))
        assertEquals(15 * 60_000L, parentalPinLockoutMillis(20))
        assertEquals(15 * 60_000L, parentalPinLockoutMillis(Int.MAX_VALUE))
    }

    @Test
    fun lockoutLabel_roundsUp() {
        assertEquals("1 secondo", parentalLockoutLabel(10, resources))
        assertEquals("30 secondi", parentalLockoutLabel(29_001, resources))
        assertEquals("1 minuto", parentalLockoutLabel(60_000, resources))
        assertEquals("2 minuti", parentalLockoutLabel(61_000, resources))
    }

    @Test
    fun verifyPin_acceptsNewAndLegacyHashes() {
        val salt = generateParentalPinSalt()
        val hash = hashParentalPin("123456", salt)
        assertTrue(hash.startsWith("pbkdf2:"))
        assertTrue(verifyParentalPin("123456", salt, hash))
        assertFalse(verifyParentalPin("123457", salt, hash))

        // PIN impostati prima di PBKDF2: restano validi così come sono salvati.
        val legacy = legacyParentalPinHash("4321", salt)
        assertTrue(verifyParentalPin("4321", salt, legacy))
        assertFalse(verifyParentalPin("1234", salt, legacy))
    }
}
