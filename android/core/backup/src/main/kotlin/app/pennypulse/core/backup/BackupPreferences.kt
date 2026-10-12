package app.pennypulse.core.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BackupState(
    val enabled: Boolean = false,
    val lastSuccess: String? = null,
    val error: String? = null,
    val connectedAccount: String? = null,
    val authorized: Boolean = false,
)

/** The automation secret is wrapped by a device-bound Keystore key and excluded from device backup. */
@Singleton
class BackupPreferences @Inject constructor(@ApplicationContext context: Context) : BackupSettings {
    private val prefs = context.getSharedPreferences("drive_backup", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(read())
    val state = current.asStateFlow()
    override val deviceId: String = prefs.getString("device", null) ?: UUID.randomUUID().toString().also {
        check(prefs.edit().putString("device", it).commit())
    }

    override fun enabled(): Boolean = prefs.getBoolean("enabled", false)
    override fun hasPassphrase(): Boolean = prefs.contains("secret")
    override fun setEnabled(value: Boolean) {
        check(prefs.edit().putBoolean("enabled", value).commit())
        current.value = read()
    }
    fun connected(label: String) {
        val edit = prefs.edit().putString("account", label).putBoolean("authorized", false)
        if (label != current.value.connectedAccount) edit.remove("success").remove("error")
        check(edit.commit())
        current.value = read()
    }
    fun authorizationGranted() {
        check(prefs.edit().putBoolean("authorized", true).remove("error").commit())
        current.value = read()
    }
    override fun success(at: String) {
        check(prefs.edit().putString("success", at).remove("error").commit())
        current.value = read()
    }
    override fun failure(reason: String) {
        check(prefs.edit().putString("error", reason).commit())
        current.value = read()
    }

    fun setPassphrase(chars: CharArray) {
        require(chars.size >= 12) { "Use at least 12 characters" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val bytes = String(chars).toByteArray(Charsets.UTF_8)
        try {
            val secret = cipher.iv + cipher.doFinal(bytes)
            check(prefs.edit().putString("secret", Base64.encodeToString(secret, Base64.NO_WRAP)).commit())
        } finally {
            bytes.fill(0)
        }
    }

    override fun passphrase(): CharArray {
        val encoded = requireNotNull(prefs.getString("secret", null)) { "Set your backup passphrase first" }
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        val plain = cipher.doFinal(bytes, 12, bytes.size - 12)
        return try {
            String(plain, Charsets.UTF_8).toCharArray()
        } finally {
            plain.fill(0)
            bytes.fill(0)
        }
    }

    fun clear() {
        check(prefs.edit().clear().putString("device", deviceId).commit())
        current.value = read()
    }

    private fun read() = BackupState(
        enabled(),
        prefs.getString("success", null),
        prefs.getString("error", null),
        prefs.getString("account", null),
        prefs.getBoolean("authorized", false),
    )
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("penny-backup-wrap", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("penny-backup-wrap", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
            )
        }.generateKey()
    }
}

interface BackupSettings {
    val deviceId: String
    fun enabled(): Boolean
    fun hasPassphrase(): Boolean
    fun setEnabled(value: Boolean)
    fun success(at: String)
    fun failure(reason: String)
    fun passphrase(): CharArray
}
