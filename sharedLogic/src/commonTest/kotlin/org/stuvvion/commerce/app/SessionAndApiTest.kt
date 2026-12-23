package org.stuvvion.commerce.app

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.stuvvion.commerce.app.auth.InMemorySecureStorage
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SecureStorage
import org.stuvvion.commerce.app.auth.SecureTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.auth.SessionState
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.core.ApiResult

class SessionAndApiTest {
    @Test fun signInReadsOrganizationAndRoleFromTheToken() = runTest {
        val http = mockClient { req ->
            assertEquals("/api/v1/tenant/auth/login", req.url.encodedPath)
            json("""{"accessToken":"${jwt()}","refreshToken":"r1","expiresIn":900}""")
        }
        val s = SessionManager(testConfig, http, InMemoryTokenStore())
        s.signIn("ana@shop.ec", "secret")
        val state = assertIs<SessionState.SignedIn>(s.state.value)
        assertEquals(ORG, state.user.organizationId)
        assertTrue(state.user.canWrite)
    }

    @Test fun wrongPasswordShowsAGenericMessage() = runTest {
        val s = SessionManager(testConfig, mockClient { json("""{"code":"invalid"}""", HttpStatusCode.Unauthorized) }, InMemoryTokenStore())
        s.signIn("ana@shop.ec", "bad")
        assertEquals("Correo o contraseña incorrectos", assertIs<SessionState.SignedOut>(s.state.value).message)
    }

    @Test fun aTokenWithoutOrganizationIsRejected() = runTest {
        val s = SessionManager(testConfig, mockClient { json("""{"accessToken":"${jwt(org = null)}","expiresIn":900}""") }, InMemoryTokenStore())
        s.signIn("admin@stuvvion.com", "x")
        assertIs<SessionState.SignedOut>(s.state.value)
    }

    @Test fun apiRefreshesOnceAfter401AndRetries() = runTest {
        val seen = mutableListOf<String>()
        val fresh = jwt(role = "MEMBER")
        val http = mockClient { req ->
            val path = req.url.encodedPath
            seen += "$path ${req.headers[HttpHeaders.Authorization]?.takeLast(6)}"
            when (path) {
                "/api/v1/tenant/auth/login" -> json("""{"accessToken":"${jwt()}","refreshToken":"r1","expiresIn":900}""")
                "/api/v1/tenant/auth/refresh" -> json("""{"accessToken":"$fresh","refreshToken":"r2","expiresIn":900}""")
                else -> if (req.headers[HttpHeaders.Authorization] == "Bearer $fresh")
                    json("""[{"id":"s1","code":"web","name":"Web","status":"ACTIVE","defaultCurrency":"USD","defaultLocale":"es-EC","timezone":"America/Guayaquil","createdAt":"2026-12-18T00:00:00Z","updatedAt":"2026-12-18T00:00:00Z"}]""")
                else json("""{"code":"unauthorized","message":"expired"}""", HttpStatusCode.Unauthorized)
            }
        }
        val session = SessionManager(testConfig, http, InMemoryTokenStore())
        session.signIn("ana@shop.ec", "secret")
        val r = assertIs<ApiResult.Ok<List<org.stuvvion.commerce.app.commerce.Store>>>(CommerceApi(testConfig, http, session).stores())
        assertEquals("web", r.value.single().code)
        assertEquals(1, seen.count { it.startsWith("/api/v1/tenant/auth/refresh") })
        assertEquals(2, seen.count { it.startsWith("/api/v1/admin/stores") })
    }

    @Test fun planLimitErrorsAreExplainedToThePerson() = runTest {
        val http = mockClient { req ->
            if (req.url.encodedPath.endsWith("/login")) json("""{"accessToken":"${jwt()}","expiresIn":900}""")
            else json("""{"code":"subscription_required","message":"store limit reached (1)"}""", HttpStatusCode.PaymentRequired)
        }
        val session = SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") }
        val r = assertIs<ApiResult.Failure>(CommerceApi(testConfig, http, session).createStore(org.stuvvion.commerce.app.commerce.CreateStore("b", "B", "USD", "es-EC", "UTC")))
        assertEquals("Tu plan no permite esta operación (store limit reached (1)).", r.error.userMessage())
    }

    @Test fun networkFailureNeverThrows() = runTest {
        val http = mockClient { req -> if (req.url.encodedPath.endsWith("/login")) json("""{"accessToken":"${jwt()}","expiresIn":900}""") else error("connection refused") }
        val session = SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") }
        assertEquals(0, assertIs<ApiResult.Failure>(CommerceApi(testConfig, http, session).orders()).error.status)
    }

    @Test fun theSessionSurvivesRestartingTheApp() = runTest {
        val storage = InMemorySecureStorage()
        val http = mockClient { json("""{"accessToken":"${jwt()}","refreshToken":"r1","expiresIn":900}""") }
        SessionManager(testConfig, http, SecureTokenStore(storage)).signIn("a@b.ec", "x")
        val reopened = SessionManager(testConfig, http, SecureTokenStore(storage)).also { it.restore() }
        assertIs<SessionState.SignedIn>(reopened.state.value)
        reopened.signOut()
        val afterSignOut = SessionManager(testConfig, http, SecureTokenStore(storage)).also { it.restore() }
        assertIs<SessionState.SignedOut>(afterSignOut.state.value)
    }

    @Test fun onlyARejectedRefreshClosesTheSession() = runTest {
        var status = HttpStatusCode.ServiceUnavailable
        val http = mockClient { req ->
            if (req.url.encodedPath.endsWith("/login")) json("""{"accessToken":"${jwt()}","refreshToken":"r1","expiresIn":1}""") else json("{}", status)
        }
        val storage = InMemorySecureStorage()
        SessionManager(testConfig, http, SecureTokenStore(storage)).signIn("a@b.ec", "x")
        val offline = SessionManager(testConfig, http, SecureTokenStore(storage)).also { it.restore() }
        assertIs<SessionState.SignedIn>(offline.state.value)
        assertEquals(jwt(), offline.accessToken())
        status = HttpStatusCode.Unauthorized
        assertEquals(null, offline.accessToken())
        assertEquals("Tu sesión expiró", assertIs<SessionState.SignedOut>(offline.state.value).message)
        assertEquals(null, SecureTokenStore(storage).load())
    }

    @Test fun aBrokenSecureStoreDoesNotBlockSigningIn() = runTest {
        val broken = object : SecureStorage {
            override fun get(key: String): String? = error("locked")
            override fun put(key: String, value: String) = error("locked")
            override fun remove(key: String) = error("locked")
        }
        val s = SessionManager(testConfig, mockClient { json("""{"accessToken":"${jwt()}","expiresIn":900}""") }, SecureTokenStore(broken))
        s.restore(); s.signIn("a@b.ec", "x")
        assertIs<SessionState.SignedIn>(s.state.value)
    }
}
