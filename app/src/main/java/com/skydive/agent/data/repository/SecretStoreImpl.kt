package com.skydive.agent.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.skydive.agent.data.security.KeystoreCryptoManager
import com.skydive.agent.domain.repository.SecretKey
import com.skydive.agent.domain.repository.SecretStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.secretsDataStore: DataStore<Preferences> by preferencesDataStore(name = "skydive_secrets")

/**
 * Stores ONLY AES-256-GCM ciphertexts encrypted with Android Keystore.
 * Raw API keys never touch disk in plaintext.
 */
@Singleton
class SecretStoreImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoManager: KeystoreCryptoManager
) : SecretStore {

    override val configuredKeys: Flow<Set<SecretKey>> = context.secretsDataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            SecretKey.entries.filterTo(mutableSetOf()) { key ->
                !prefs[prefKeyFor(key)].isNullOrBlank()
            }
        }

    override suspend fun saveSecret(key: SecretKey, value: String) = withContext(Dispatchers.IO) {
        val trimmed = value.trim()
        context.secretsDataStore.edit { prefs ->
            if (trimmed.isEmpty()) {
                prefs.remove(prefKeyFor(key))
            } else {
                prefs[prefKeyFor(key)] = cryptoManager.encrypt(trimmed)
            }
        }
        Unit
    }

    override suspend fun getSecret(key: SecretKey): String? = withContext(Dispatchers.IO) {
        val encrypted = context.secretsDataStore.data
            .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
            .first()[prefKeyFor(key)]
            ?: return@withContext null
        cryptoManager.decrypt(encrypted)
    }

    override suspend fun deleteSecret(key: SecretKey) = withContext(Dispatchers.IO) {
        context.secretsDataStore.edit { prefs -> prefs.remove(prefKeyFor(key)) }
        Unit
    }

    override suspend fun clearAllSecrets() = withContext(Dispatchers.IO) {
        context.secretsDataStore.edit { it.clear() }
        Unit
    }

    private fun prefKeyFor(key: SecretKey): Preferences.Key<String> =
        stringPreferencesKey("enc_${key.storageName}")
}
