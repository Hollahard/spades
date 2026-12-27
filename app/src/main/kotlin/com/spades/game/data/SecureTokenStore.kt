package com.spades.game.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.spades.game.core.profile.AuthProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class OnlineSessionCredentials(
    val userId: String,
    val displayName: String,
    val authProvider: AuthProvider = AuthProvider.FRIEND_BOOTH,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val serverUrl: String = DEFAULT_ONLINE_SERVER_URL,
    val lastRoomCode: String? = null,
    val lastReconnectToken: String? = null
) {
    companion object {
        // Production Render server URL (override in Lobby Room Server settings for local testing)
        const val DEFAULT_ONLINE_SERVER_URL = "https://hollahard-spades-server.onrender.com"
    }
}

interface OnlineCredentialStore {
    fun saveCredentials(creds: OnlineSessionCredentials)
    fun loadCredentials(): OnlineSessionCredentials?
    fun updateReconnectInfo(roomCode: String?, reconnectToken: String?)
    fun clearCredentials()
}

class InMemoryOnlineCredentialStore : OnlineCredentialStore {
    private var current: OnlineSessionCredentials? = null

    override fun saveCredentials(creds: OnlineSessionCredentials) {
        current = creds
    }

    override fun loadCredentials(): OnlineSessionCredentials? = current

    override fun updateReconnectInfo(roomCode: String?, reconnectToken: String?) {
        current = current?.copy(lastRoomCode = roomCode, lastReconnectToken = reconnectToken)
    }

    override fun clearCredentials() {
        current = null
    }
}

/**
 * Encrypts online JWTs, refresh tokens, and reconnect tokens on disk using an
 * Android Keystore AES-256-GCM key with zero external crypto dependencies.
 */
class SecureTokenStore(context: Context) : OnlineCredentialStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Synchronized
    override fun saveCredentials(creds: OnlineSessionCredentials) {
        val plaintext = json.encodeToString(creds).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)

        prefs.edit()
            .putString(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
            .putString(KEY_PAYLOAD, Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
    }

    @Synchronized
    override fun loadCredentials(): OnlineSessionCredentials? {
        val ivB64 = prefs.getString(KEY_IV, null) ?: return null
        val payloadB64 = prefs.getString(KEY_PAYLOAD, null) ?: return null

        return runCatching {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(payloadB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            json.decodeFromString<OnlineSessionCredentials>(plaintext)
        }.onFailure {
            clearCredentials()
        }.getOrNull()
    }

    @Synchronized
    override fun updateReconnectInfo(roomCode: String?, reconnectToken: String?) {
        val existing = loadCredentials() ?: return
        saveCredentials(existing.copy(lastRoomCode = roomCode, lastReconnectToken = reconnectToken))
    }

    @Synchronized
    override fun clearCredentials() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "spades_online_auth_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "spades_secure_online_prefs"
        private const val KEY_IV = "enc_iv"
        private const val KEY_PAYLOAD = "enc_payload"
    }
}
