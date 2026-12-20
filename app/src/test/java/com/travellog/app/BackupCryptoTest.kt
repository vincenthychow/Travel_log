package com.travellog.app

import com.travellog.app.domain.BackupCrypto
import com.travellog.app.domain.InvalidBackupPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class BackupCryptoTest {

    @Test
    fun roundTripEncryptAndDecryptRestoresExactBytes() {
        val plaintext = ("Travel Log backup payload 日本語 ✈️ " + "x".repeat(150_000)).toByteArray(Charsets.UTF_8)
        val password = "correct horse battery staple".toCharArray()

        val encryptedOut = ByteArrayOutputStream()
        BackupCrypto.encryptStream(ByteArrayInputStream(plaintext), encryptedOut, password, iterations = 1_000)
        val encryptedBytes = encryptedOut.toByteArray()

        assertTrue(encryptedBytes.size > plaintext.size)
        assertFalse(plaintext.contentEquals(encryptedBytes))

        val decryptedOut = ByteArrayOutputStream()
        BackupCrypto.decryptStream(ByteArrayInputStream(encryptedBytes), decryptedOut, password)
        assertArrayEquals(plaintext, decryptedOut.toByteArray())
    }

    @Test(expected = InvalidBackupPasswordException::class)
    fun wrongPasswordThrowsInvalidBackupPasswordException() {
        val plaintext = "secret trip data".toByteArray(Charsets.UTF_8)
        val encryptedOut = ByteArrayOutputStream()
        BackupCrypto.encryptStream(
            ByteArrayInputStream(plaintext),
            encryptedOut,
            "right-password".toCharArray(),
            iterations = 1_000
        )
        BackupCrypto.decryptStream(
            ByteArrayInputStream(encryptedOut.toByteArray()),
            ByteArrayOutputStream(),
            "wrong-password".toCharArray()
        )
    }

    @Test(expected = InvalidBackupPasswordException::class)
    fun tamperedCiphertextFailsAuthentication() {
        val plaintext = "integrity check payload".toByteArray(Charsets.UTF_8)
        val password = "my-strong-password".toCharArray()
        val encryptedOut = ByteArrayOutputStream()
        BackupCrypto.encryptStream(ByteArrayInputStream(plaintext), encryptedOut, password, iterations = 1_000)

        val tampered = encryptedOut.toByteArray()
        tampered[tampered.lastIndex] = (tampered[tampered.lastIndex].toInt() xor 0xFF).toByte()

        BackupCrypto.decryptStream(ByteArrayInputStream(tampered), ByteArrayOutputStream(), password)
    }

    @Test
    fun invalidHeaderIsRejected() {
        val bogus = "NOT_A_TRAVEL_LOG_BACKUP_FILE_1234567890_PADDING".toByteArray(Charsets.UTF_8)
        var threwIo = false
        try {
            BackupCrypto.decryptStream(ByteArrayInputStream(bogus), ByteArrayOutputStream(), "secret".toCharArray())
        } catch (e: IOException) {
            threwIo = true
        }
        assertTrue(threwIo)
    }

    @Test
    fun headerMagicIsTlbk() {
        val out = ByteArrayOutputStream()
        BackupCrypto.encryptStream(
            ByteArrayInputStream("abc".toByteArray()),
            out,
            "pw1234".toCharArray(),
            iterations = 1_000
        )
        val headerMagic = String(out.toByteArray().copyOfRange(0, 4), Charsets.US_ASCII)
        assertEquals("TLBK", headerMagic)
    }
}
