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

/** Message key shown when a backup was written by a newer app (P9 A1). */
const val BACKUP_FORMAT_UNKNOWN = "backup_format_unknown"

/** Thrown for a backup whose magic number no known format claims; the app needs updating. */
class UnknownBackupFormatException : IllegalArgumentException(BACKUP_FORMAT_UNKNOWN)

/** One on-disk backup format, chosen by its first four bytes (docs/formats/backup.md). */
internal interface BackupFormat {
    val magic: Int
    fun encrypt(plain: ByteArray, passphrase: CharArray, random: SecureRandom): ByteArray
    fun decrypt(encrypted: ByteArray, passphrase: CharArray): ByteArray
}

/** Dispatches on the magic number. New formats are added here; "PPB1" never changes. */
object BackupCrypto {
    private val current: BackupFormat = BackupFormatV1
    private val formats: Map<Int, BackupFormat> = listOf(BackupFormatV1).associateBy { it.magic }

    fun encrypt(plain: ByteArray, passphrase: CharArray, random: SecureRandom = SecureRandom()): ByteArray =
        current.encrypt(plain, passphrase, random)

    fun decrypt(encrypted: ByteArray, passphrase: CharArray): ByteArray {
        require(encrypted.size >= 4) { "Invalid backup size" }
        val magic = DataInputStream(ByteArrayInputStream(encrypted, 0, 4)).readInt()
        val format = formats[magic] ?: throw UnknownBackupFormatException()
        return format.decrypt(encrypted, passphrase)
    }
}

/** Format v1, magic "PPB1": PBKDF2-SHA256 600k rounds, AES-256-GCM, 36-byte header as AAD. */
internal object BackupFormatV1 : BackupFormat {
    override val magic = 0x50504231
    private const val ITERATIONS = 600_000
    private const val MAX_BYTES = 64 * 1024 * 1024

    override fun encrypt(plain: ByteArray, passphrase: CharArray, random: SecureRandom): ByteArray {
        require(passphrase.size >= 12) { "Use a passphrase of at least 12 characters" }
        require(plain.size <= MAX_BYTES)
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val header = ByteArrayOutputStream().also { out ->
            DataOutputStream(out).use {
                it.writeInt(magic)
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

    override fun decrypt(encrypted: ByteArray, passphrase: CharArray): ByteArray {
        require(encrypted.size in 56..MAX_BYTES + 128) { "Invalid backup size" }
        val input = DataInputStream(ByteArrayInputStream(encrypted))
        require(input.readInt() == magic) { "Unsupported backup format" }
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
