package app.pennypulse.core.backup

import kotlin.test.*
import org.junit.Test

class BackupCryptoTest {
    private val passphrase = "correct horse battery staple".toCharArray()

    @Test fun encryptingBinaryAndUnicodeData_roundTripsEveryByte() {
        val plain = ByteArray(256) { it.toByte() } + "₹ नमस्ते\n".toByteArray()
        assertContentEquals(plain, BackupCrypto.decrypt(BackupCrypto.encrypt(plain, passphrase), passphrase))
    }

    @Test fun decryptingWithWrongPassphrase_refusesUnauthenticatedData() {
        val encrypted = BackupCrypto.encrypt(byteArrayOf(1, 2, 3, 4), passphrase)
        assertFailsWith<java.security.GeneralSecurityException> {
            BackupCrypto.decrypt(encrypted, "another long passphrase".toCharArray())
        }
    }

    @Test fun changingCiphertextOrAuthenticatedSaltOrIv_refusesTheBackup() {
        val encrypted = BackupCrypto.encrypt(ByteArray(32) { it.toByte() }, passphrase)
        for (index in listOf(8, 24, 36, encrypted.lastIndex)) {
            val corrupt = encrypted.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFailsWith<java.security.GeneralSecurityException> { BackupCrypto.decrypt(corrupt, passphrase) }
        }
    }

    @Test fun invalidMagicOrKdfParametersOrTruncatedHeader_areRejected() {
        val encrypted = BackupCrypto.encrypt(ByteArray(32), passphrase)
        for (index in listOf(0, 4)) {
            val corrupt = encrypted.copyOf().also { it[index] = (it[index].toInt() xor 1).toByte() }
            assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(corrupt, passphrase) }
        }
        for (length in listOf(0, 4, 35, 55)) {
            assertFailsWith<IllegalArgumentException> { BackupCrypto.decrypt(encrypted.copyOf(length), passphrase) }
        }
    }

    @Test fun shortPassphrase_isRefusedBeforeEncryption() {
        assertFailsWith<IllegalArgumentException> { BackupCrypto.encrypt(byteArrayOf(1), "short".toCharArray()) }
    }

    @Test fun encryptingTheSameDatabaseTwice_usesFreshSaltAndNonce() {
        val plain = ByteArray(32)
        val first = BackupCrypto.encrypt(plain, passphrase)
        val second = BackupCrypto.encrypt(plain, passphrase)
        assertFalse(first.contentEquals(second))
        assertContentEquals(plain, BackupCrypto.decrypt(second, passphrase))
    }
}
