package org.stuvvion.commerce.app.auth

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Tokens de la sesión. `toString` los oculta para que nunca acaben en logs. */
@Serializable
class AuthTokens(val accessToken: String, val refreshToken: String?, val expiresAtMs: Long) {
    fun isExpired(nowMs: Long, skewMs: Long = 30_000): Boolean = nowMs + skewMs >= expiresAtMs
    override fun toString(): String = "AuthTokens(<redacted>)"
}

/** Lo que la app necesita del JWT de cliente de Management. Solo para la UI: la autorización real la decide el backend. */
data class SessionUser(val email: String?, val organizationId: String, val role: String) {
    val canWrite: Boolean get() = role == "OWNER"
}

sealed class SessionState {
    data object Unknown : SessionState()
    data object SigningIn : SessionState()
    data class SignedOut(val message: String? = null) : SessionState()
    data class SignedIn(val user: SessionUser) : SessionState()
}

/** Almacenamiento de tokens. [SecureTokenStore] usa el almacén seguro de la plataforma; [InMemoryTokenStore] (web) no persiste. */
interface TokenStore {
    suspend fun load(): AuthTokens?
    suspend fun save(tokens: AuthTokens)
    suspend fun clear()
}

class InMemoryTokenStore : TokenStore {
    private var tokens: AuthTokens? = null
    override suspend fun load() = tokens
    override suspend fun save(tokens: AuthTokens) { this.tokens = tokens }
    override suspend fun clear() { tokens = null }
}

/** Lectura (sin verificar firma) de las claims del JWT: la firma la verifica StuvCommerce en cada petición. */
@OptIn(ExperimentalEncodingApi::class)
internal object JwtClaims {
    fun parse(token: String): JsonObject? = runCatching {
        val payload = token.split('.')[1]
        val bytes = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT_OPTIONAL).decode(payload)
        Json.parseToJsonElement(bytes.decodeToString()) as JsonObject
    }.getOrNull()

    fun user(token: String): SessionUser? {
        val c = parse(token) ?: return null
        val org = c["org_id"]?.jsonPrimitive?.contentOrNull ?: return null
        val role = c["role"]?.jsonPrimitive?.contentOrNull ?: return null
        val email = (c["email"] ?: c["sub"])?.jsonPrimitive?.contentOrNull
        return SessionUser(email, org, role)
    }

    fun expiresAtMs(token: String): Long? = parse(token)?.get("exp")?.jsonPrimitive?.longOrNull?.times(1000)
}
