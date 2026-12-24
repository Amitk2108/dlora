package com.amitdevstudio.dlora.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Download logins remembered per site ("Remember for this site" in the add screen). Passwords are encrypted with
 * a key that never leaves the Android Keystore; they are never put in backups or logs.
 */
class Logins(context: Context) {
    private val prefs = context.getSharedPreferences("logins", Context.MODE_PRIVATE)

    fun get(host: String): Pair<String, String>? {
        val user = prefs.getString("$host.user", null) ?: return null
        val pass = prefs.getString("$host.pass", null)?.let { runCatching { decrypt(it) }.getOrNull() } ?: return null
        return user to pass
    }

    fun save(host: String, user: String, password: String) {
        prefs.edit().putString("$host.user", user).putString("$host.pass", encrypt(password)).apply()
    }

    fun forget(host: String) = prefs.edit().remove("$host.user").remove("$host.pass").apply()

    /** Every site with a remembered login and its user name (passwords are not read here). */
    fun all(): List<Pair<String, String>> = prefs.all.keys.filter { it.endsWith(".user") }.map { k ->
        k.removeSuffix(".user") to prefs.getString(k, "").orEmpty()
    }.sortedBy { it.first }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray())
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    private fun decrypt(value: String): String {
        val sealed = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, 12)) }
        return String(cipher.doFinal(sealed, 12, sealed.size - 12))
    }

    private companion object {
        const val ALIAS = "dlora_logins"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
