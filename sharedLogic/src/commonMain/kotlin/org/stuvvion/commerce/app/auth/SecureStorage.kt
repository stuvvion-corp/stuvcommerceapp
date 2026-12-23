package org.stuvvion.commerce.app.auth

import org.stuvvion.commerce.app.core.AppJson

/**
 * Almacén de secretos por plataforma.
 * Android: Keystore (AES-GCM) · iOS: Keychain · Mac y Windows: archivo cifrado con clave del sistema · Web: solo memoria.
 */
interface SecureStorage {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

/** Memoria volátil: Web y pruebas. */
class InMemorySecureStorage : SecureStorage {
    private val data = HashMap<String, String>()
    override fun get(key: String): String? = data[key]
    override fun put(key: String, value: String) { data[key] = value }
    override fun remove(key: String) { data.remove(key) }
}

/** Guarda la sesión en el almacén seguro. Si el almacén falla, la sesión sigue en memoria y se pide de nuevo al reabrir. */
class SecureTokenStore(private val storage: SecureStorage) : TokenStore {
    override suspend fun load(): AuthTokens? = runCatching { storage.get(KEY)?.let { AppJson.decodeFromString<AuthTokens>(it) } }.getOrNull()
    override suspend fun save(tokens: AuthTokens) {
        // No dejar una sesión anterior si la nueva no se pudo guardar.
        runCatching { storage.put(KEY, AppJson.encodeToString(tokens)) }.onFailure { clear() }
    }
    override suspend fun clear() { runCatching { storage.remove(KEY) } }

    private companion object { const val KEY = "auth.tokens" }
}
