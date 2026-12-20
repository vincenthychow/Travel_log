package com.travellog.app.domain

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class InvalidBackupPasswordException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Zero-dependency AES-256-GCM streaming wrapper for Travel Log (.tlog) backup archives.
 *
 * Binary layout (37-byte header bound as GCM AAD):
 * - [0..3]   Magic bytes: "TLBK"
 * - [4]      Format version: 1
 * - [5..20]  16-byte random PBKDF2 salt
 * - [21..32] 12-byte random GCM IV
 * - [33..36] 4-byte big-endian PBKDF2 iteration count (default 120,000)
 * - [37..]   AES-256-GCM ciphertext + 128-bit authentication tag
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('T'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val FORMAT_VERSION: Byte = 1
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val HEADER_LEN = 4 + 1 + SALT_LEN + IV_LEN + 4
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val DEFAULT_ITERATIONS = 120_000
    private const val BUFFER_SIZE = 64 * 1024

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()

    fun encryptStream(
        input: InputStream,
        output: OutputStream,
        password: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ) {
        require(password.isNotEmpty()) { "Passphrase must not be empty" }
        require(iterations >= 1_000) { "Iteration count must be at least 1,000" }

        val salt = ByteArray(SALT_LEN).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { secureRandom.nextBytes(it) }
        val header = buildHeader(salt, iv, iterations)
        val keyBytes = deriveKey(password, salt, iterations)

        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)

            output.write(header)

            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                if (read > 0) {
                    val out = cipher.update(buffer, 0, read)
                    if (out != null && out.isNotEmpty()) {
                        output.write(out)
                    }
                }
            }
            val finalBytes = cipher.doFinal()
            if (finalBytes != null && finalBytes.isNotEmpty()) {
                output.write(finalBytes)
            }
            output.flush()
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    fun decryptStream(
        input: InputStream,
        output: OutputStream,
        password: CharArray
    ) {
        require(password.isNotEmpty()) { "Passphrase must not be empty" }

        val header = readExact(input, HEADER_LEN)
            ?: throw IOException("Backup file is truncated or invalid")

        for (i in MAGIC.indices) {
            if (header[i] != MAGIC[i]) {
                throw IOException("Not a valid Travel Log encrypted backup file")
            }
        }
        val version = header[4]
        if (version != FORMAT_VERSION) {
            throw IOException("Unsupported backup format version: $version")
        }

        val salt = header.copyOfRange(5, 5 + SALT_LEN)
        val iv = header.copyOfRange(5 + SALT_LEN, 5 + SALT_LEN + IV_LEN)
        val iterations = ByteBuffer.wrap(header, 5 + SALT_LEN + IV_LEN, 4).int
        if (iterations < 1_000 || iterations > 2_000_000) {
            throw IOException("Invalid backup key derivation parameters")
        }

        val keyBytes = deriveKey(password, salt, iterations)
        try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            val keySpec = SecretKeySpec(keyBytes, "AES")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(header)

            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                if (read > 0) {
                    val out = cipher.update(buffer, 0, read)
                    if (out != null && out.isNotEmpty()) {
                        output.write(out)
                    }
                }
            }
            val finalBytes = try {
                cipher.doFinal()
            } catch (e: AEADBadTagException) {
                throw InvalidBackupPasswordException(
                    "Incorrect passphrase or corrupted backup file",
                    e
                )
            }
            if (finalBytes != null && finalBytes.isNotEmpty()) {
                output.write(finalBytes)
            }
            output.flush()
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }
    }

    private fun buildHeader(salt: ByteArray, iv: ByteArray, iterations: Int): ByteArray {
        val buf = ByteBuffer.allocate(HEADER_LEN)
        buf.put(MAGIC)
        buf.put(FORMAT_VERSION)
        buf.put(salt)
        buf.put(iv)
        buf.putInt(iterations)
        return buf.array()
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_BITS)
        try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun readExact(input: InputStream, length: Int): ByteArray? {
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read == -1) return null
            offset += read
        }
        return out
    }
}
