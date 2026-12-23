package org.stuvvion.commerce.app.auth

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import org.stuvvion.commerce.app.core.AppConfig

/**
 * Sesión del comerciante contra Management (portal de clientes, mismo contrato que usa `manager`):
 * `POST /api/v1/tenant/auth/login|refresh|logout`. El access token es el JWT que StuvCommerce acepta (`org_id`, `role`).
 */
class SessionManager(
    private val config: AppConfig,
    private val http: HttpClient,
    private val store: TokenStore,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()
    private val mutex = Mutex()
    private var tokens: AuthTokens? = null

    suspend fun restore() = mutex.withLock {
        val saved = store.load()
        if (saved == null) { _state.value = SessionState.SignedOut(); return@withLock }
        if (!saved.isExpired(now())) { accept(saved); return@withLock }
        when (val r = refreshLocked(saved)) {
            is Renewal.Renewed -> accept(r.tokens)
            Renewal.Rejected -> expire()
            Renewal.Unavailable -> accept(saved)
        }
    }

    suspend fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isEmpty()) { _state.value = SessionState.SignedOut("Escribe tu correo y tu contraseña"); return }
        _state.value = SessionState.SigningIn
        val message = try {
            val r = http.post("${config.management}/api/v1/tenant/auth/login") {
                contentType(ContentType.Application.Json); setBody(Credentials(email.trim(), password))
            }
            when {
                r.status.isSuccess() -> {
                    val t = toTokens(r.body<TokenAnswer>())
                    if (JwtClaims.user(t.accessToken) == null) "Tu cuenta no pertenece a una organización cliente"
                    else { mutex.withLock { accept(t) }; null }
                }
                r.status.value == 429 -> "Demasiados intentos. Espera un momento."
                r.status.value in 400..403 -> "Correo o contraseña incorrectos"
                else -> "El servicio de acceso no está disponible"
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { "Sin conexión con el servicio de acceso" }
        if (message != null) _state.value = SessionState.SignedOut(message)
    }

    /** Token vigente para llamar a StuvCommerce; refresca si está por expirar. null = hay que volver a iniciar sesión. */
    suspend fun accessToken(): String? = mutex.withLock {
        val t = tokens ?: return@withLock null
        if (!t.isExpired(now())) return@withLock t.accessToken
        when (val r = refreshLocked(t)) {
            is Renewal.Renewed -> { accept(r.tokens); r.tokens.accessToken }
            Renewal.Rejected -> { expire(); null }
            Renewal.Unavailable -> t.accessToken // la petición mostrará el error de conexión
        }
    }

    /** Tras un 401 del API: un único reintento de refresco; si falla, cierra la sesión. */
    suspend fun onUnauthorized(): String? = mutex.withLock {
        when (val r = tokens?.let { refreshLocked(it) } ?: Renewal.Rejected) {
            is Renewal.Renewed -> { accept(r.tokens); r.tokens.accessToken }
            Renewal.Rejected -> { expire(); null }
            Renewal.Unavailable -> null
        }
    }

    suspend fun signOut() {
        val t = mutex.withLock { tokens.also { tokens = null; store.clear() } }
        _state.value = SessionState.SignedOut()
        // Mejor esfuerzo: la sesión local se borra aunque Management no responda.
        if (t != null) runCatching { http.post("${config.management}/api/v1/tenant/auth/logout") { bearerAuth(t.accessToken) } }
    }

    private suspend fun accept(t: AuthTokens) {
        val user = JwtClaims.user(t.accessToken) ?: run { _state.value = SessionState.SignedOut("Sesión no válida"); return }
        tokens = t; store.save(t)
        _state.value = SessionState.SignedIn(user)
    }

    private suspend fun expire() { tokens = null; store.clear(); _state.value = SessionState.SignedOut("Tu sesión expiró") }

    /** Solo un rechazo de Management cierra la sesión; sin conexión o con el servicio caído se conserva. */
    private sealed class Renewal {
        class Renewed(val tokens: AuthTokens) : Renewal()
        data object Rejected : Renewal()
        data object Unavailable : Renewal()
    }

    private suspend fun refreshLocked(t: AuthTokens): Renewal {
        val refresh = t.refreshToken ?: return Renewal.Rejected
        return try {
            val r = http.post("${config.management}/api/v1/tenant/auth/refresh") { contentType(ContentType.Application.Json); setBody(Refresh(refresh)) }
            when {
                r.status.isSuccess() -> Renewal.Renewed(toTokens(r.body<TokenAnswer>()))
                r.status.value in 400..403 -> Renewal.Rejected
                else -> Renewal.Unavailable
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Renewal.Unavailable }
    }

    private fun toTokens(a: TokenAnswer): AuthTokens {
        val ttl = a.expiresInSeconds ?: a.expiresIn
        val exp = ttl?.let { now() + it * 1000 } ?: JwtClaims.expiresAtMs(a.accessToken) ?: (now() + 5 * 60_000)
        return AuthTokens(a.accessToken, a.refreshToken, exp)
    }

    @Serializable private data class Credentials(val email: String, val password: String)
    @Serializable private data class Refresh(val refreshToken: String)
    @Serializable internal data class TokenAnswer(val accessToken: String, val refreshToken: String? = null, val expiresIn: Long? = null, val expiresInSeconds: Long? = null)
}
