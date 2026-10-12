package app.pennypulse.core.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Versioned authenticated envelope. Header parameters are bounded before any key derivation. */
object BackupCrypto {
    private const val ITERATIONS = 600_000
    private const val MAGIC = 0x50504231
    private const val MAX_BYTES = 64 * 1024 * 1024

    fun encrypt(plain: ByteArray, passphrase: CharArray, random: SecureRandom = SecureRandom()): ByteArray {
        require(passphrase.size >= 12) { "Use a passphrase of at least 12 characters" }
        require(plain.size <= MAX_BYTES)
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val header = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).use {
                it.writeInt(MAGIC)
                it.writeInt(ITERATIONS)
                it.write(salt)
                it.write(iv)
            }
        }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, derive(passphrase, salt, ITERATIONS), GCMParameterSpec(128, iv))
        cipher.updateAAD(header)
        return header + cipher.doFinal(plain)
    }

    fun decrypt(encrypted: ByteArray, passphrase: CharArray): ByteArray {
        require(encrypted.size in 56..MAX_BYTES + 128) { "Invalid backup size" }
        val input = DataInputStream(ByteArrayInputStream(encrypted))
        require(input.readInt() == MAGIC) { "Unsupported backup format" }
        val rounds = input.readInt()
        require(rounds == ITERATIONS) { "Unsupported key derivation parameters" }
        val salt = ByteArray(16).also(input::readFully)
        val iv = ByteArray(12).also(input::readFully)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, derive(passphrase, salt, rounds), GCMParameterSpec(128, iv))
        cipher.updateAAD(encrypted.copyOfRange(0, 36))
        return cipher.doFinal(encrypted, 36, encrypted.size - 36)
    }

    private fun derive(passphrase: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, rounds, 256)
        return try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            try {
                SecretKeySpec(bytes, "AES")
            } finally {
                bytes.fill(0)
            }
        } finally {
            spec.clearPassword()
        }
    }
}
