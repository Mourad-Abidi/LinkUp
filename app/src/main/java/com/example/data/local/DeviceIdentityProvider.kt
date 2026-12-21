package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.util.UUID

/**
 * Generates and persists a unique cryptographic installation identifier per LinkUp installation.
 * Clearing app data or uninstalling regenerates this ID, ensuring the backend enforces single-device
 * binding and prevents bypassing active-device locks via reinstall or data clear.
 */
class DeviceIdentityProvider(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        SecurityEncryptionHelper.init(appContext)
    }

    @Synchronized
    fun getOrCreateDeviceId(): String {
        val existingCipher = prefs.getString(KEY_DEVICE_ID_CIPHER, null)
        val existingIv = prefs.getString(KEY_DEVICE_ID_IV, null)
        if (!existingCipher.isNullOrBlank() && !existingIv.isNullOrBlank()) {
            val decrypted = SecurityEncryptionHelper.decryptBytes(existingCipher, existingIv)
                ?.toString(Charsets.UTF_8)
                ?.trim()
            if (!decrypted.isNullOrBlank() && decrypted.length >= 8) {
                return decrypted
            }
        }

        val generated = UUID.randomUUID().toString()
        val encrypted = SecurityEncryptionHelper.encrypt(generated)
        prefs.edit()
            .putString(KEY_DEVICE_ID_CIPHER, encrypted.cipherTextBase64)
            .putString(KEY_DEVICE_ID_IV, encrypted.ivBase64)
            .commit()
        return generated
    }

    fun getDeviceDisplayName(): String {
        val mfg = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        val mdl = Build.MODEL.orEmpty().trim()
        val combined = when {
            mdl.isBlank() && mfg.isBlank() -> "Android Device"
            mdl.startsWith(mfg, ignoreCase = true) -> mdl
            else -> "$mfg $mdl".trim()
        }
        return combined.replace(Regex("[\\r\\n<>]+"), " ").trim().take(64).ifBlank { "Android Device" }
    }

    @Synchronized
    fun resetForTesting() {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val PREFS_NAME = "linkup_device_identity_v1"
        private const val KEY_DEVICE_ID_CIPHER = "device_install_id_cipher_v1"
        private const val KEY_DEVICE_ID_IV = "device_install_id_iv_v1"
    }
}
