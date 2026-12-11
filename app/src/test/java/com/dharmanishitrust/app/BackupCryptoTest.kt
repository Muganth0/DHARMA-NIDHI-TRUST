package com.dharmanishitrust.app

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupCryptoTest {
    @Test
    fun codeHasExpectedShape() {
        val code = BackupCrypto.newCode()
        assertTrue(Regex("[A-Z2-9]{4}(-[A-Z2-9]{4}){4}").matches(code))
        assertTrue(BackupCrypto.isWellFormed(code))
        assertNotEquals(code, BackupCrypto.newCode())
    }

    @Test
    fun roundTripWithSameCode() {
        val code = BackupCrypto.newCode()
        val data = "{\"tx\":[1,2,3]}".toByteArray()
        val blob = BackupCrypto.encrypt(code, data)
        assertArrayEquals(data, BackupCrypto.decrypt(code, blob))
    }

    @Test
    fun codeIsCaseAndDashInsensitive() {
        val code = BackupCrypto.newCode()
        val blob = BackupCrypto.encrypt(code, "x".toByteArray())
        val typed = code.lowercase().replace("-", " ")
        assertArrayEquals("x".toByteArray(), BackupCrypto.decrypt(typed, blob))
    }

    @Test
    fun wrongCodeOrDamagedFileIsRejected() {
        val code = BackupCrypto.newCode()
        val blob = BackupCrypto.encrypt(code, "secret".toByteArray())
        assertNull(BackupCrypto.decrypt(BackupCrypto.newCode(), blob))
        val damaged = blob.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(BackupCrypto.decrypt(code, damaged))
        assertNull(BackupCrypto.decrypt(code, ByteArray(5)))
        assertFalse(BackupCrypto.isWellFormed("ABCD-EFGH"))
    }

    @Test
    fun nextRunIsTwoAmLocalTime() {
        val zone = ZoneId.of("Asia/Kolkata")
        val evening = ZonedDateTime.of(2026, 12, 11, 22, 30, 0, 0, zone)
        assertEquals((3 * 60 + 30) * 60_000L, BackupScheduler.msUntilNext(2, evening))
        val oneAm = ZonedDateTime.of(2026, 12, 11, 1, 0, 0, 0, zone)
        assertEquals(60 * 60_000L, BackupScheduler.msUntilNext(2, oneAm))
        val exactlyTwo = ZonedDateTime.of(2026, 12, 11, 2, 0, 0, 0, zone)
        assertEquals(24 * 3_600_000L, BackupScheduler.msUntilNext(2, exactlyTwo))
    }
}
