package com.example.trafficjam.service.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.trafficjam.model.auth.StoredSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val DATASTORE_NAME = "encrypted_auth_session"
private const val KEY_ALIAS = "traffic_jam_auth_session_key"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_LENGTH_BITS = 128
private val Context.authSessionDataStore by preferencesDataStore(name = DATASTORE_NAME)

class EncryptedSessionStore(context: Context) : SessionStore {
    private val appContext = context.applicationContext

    override val session: Flow<StoredSession?> = appContext.authSessionDataStore.data
        .map { preferences ->
            val encryptedToken = preferences[Keys.ENCRYPTED_TOKEN] ?: return@map null
            val expiresAt = preferences[Keys.EXPIRES_AT] ?: return@map null
            runCatching { StoredSession(decrypt(encryptedToken), expiresAt) }.getOrNull()
        }
        .flowOn(Dispatchers.IO)

    override suspend fun getSession(): StoredSession? = session.first()

    override suspend fun saveSession(session: StoredSession) {
        val encryptedToken = withContext(Dispatchers.IO) { encrypt(session.accessToken) }
        appContext.authSessionDataStore.edit { preferences ->
            preferences[Keys.ENCRYPTED_TOKEN] = encryptedToken
            preferences[Keys.EXPIRES_AT] = session.expiresAt
        }
    }

    override suspend fun clearSession() {
        appContext.authSessionDataStore.edit { it.clear() }
    }

    private fun encrypt(value: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv + ciphertext, Base64.NO_WRAP)
    }

    private fun decrypt(encodedValue: String): String {
        val encrypted = Base64.decode(encodedValue, Base64.NO_WRAP)
        require(encrypted.size > 12) { "Encrypted session is invalid" }
        val initializationVector = encrypted.copyOfRange(0, 12)
        val ciphertext = encrypted.copyOfRange(12, encrypted.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            getOrCreateKey(),
            GCMParameterSpec(GCM_TAG_LENGTH_BITS, initializationVector)
        )
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            generateKey()
        }
    }

    private object Keys {
        val ENCRYPTED_TOKEN = stringPreferencesKey("encrypted_access_token")
        val EXPIRES_AT = stringPreferencesKey("expires_at")
    }
}
