package com.jotapeveloper.piremote.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.jotapeveloper.piremote.protocol.link.BridgeAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The one bridge this app talks to. */
data class Credentials(val address: BridgeAddress, val token: String)

/**
 * Bridge address and token. The token runs commands on the PC, so it is
 * encrypted with a key that never leaves the Android Keystore, and the
 * file is excluded from backups (see res/xml backup rules).
 */
class CredentialStore(context: Context) {

    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val _current = MutableStateFlow(load())
    val current: StateFlow<Credentials?> = _current.asStateFlow()

    fun save(c: Credentials) {
        prefs.edit {
            putString(KEY_URL, c.address.base.toString())
            putString(KEY_TOKEN, encrypt(c.token))
        }
        _current.value = c
    }

    fun clear() {
        prefs.edit { clear() }
        _current.value = null
    }

    private fun load(): Credentials? {
        val url = prefs.getString(KEY_URL, null) ?: return null
        val sealed = prefs.getString(KEY_TOKEN, null) ?: return null
        val address = BridgeAddress.parse(url) ?: return null
        // key lost (restored backup, reset keystore): ask to log in again
        val token = runCatching { decrypt(sealed) }.getOrNull() ?: return null
        return Credentials(address, token)
    }

    // --- AES-GCM with a Keystore key; stored as base64(iv | ciphertext)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(sealed: String): String {
        val raw = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, IV_LEN))
        return String(cipher.doFinal(raw, IV_LEN, raw.size - IV_LEN), Charsets.UTF_8)
    }

    private companion object {
        const val FILE = "bridge"
        const val KEY_URL = "url"
        const val KEY_TOKEN = "token"
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "pi_bridge_token"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
    }
}
