package org.stuvvion.commerce.app

import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.Customer
import org.stuvvion.commerce.app.commerce.Payment
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.state.CustomersModel
import org.stuvvion.commerce.app.state.PaymentsModel

/** Con respuestas en el formato de `stuvcommerce/docs/api/openapi.json`. */
class CustomersAndPaymentsTest {
    private val customer = Customer("c1", "ana@example.com", "Ana", null, true, "2026-12-22T10:00:00Z")
    private val pending = Payment("p1", "k1", "o1", 1150, "USD", "PENDING", true, null, "nuvei_timeout", "2026-12-22T10:00:00Z")
    private val account = """{"configured":true,"environment":"TEST","appCode":"S","clientAppCode":"C","clientAppKey":"K","vatPercent":15.00,"enabled":true,"webhookPath":"/webhooks/nuvei/$ORG","updatedAt":null}"""

    private suspend fun TestScope.api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): CommerceApi {
        val http = mockClient { if (it.url.encodedPath.endsWith("/login")) json("""{"accessToken":"${jwt()}","expiresIn":900}""") else handler(it) }
        return CommerceApi(testConfig, http, SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") })
    }
    private val HttpRequestData.text get() = (body as TextContent).text
    private val TestScope.models: CoroutineScope get() = backgroundScope

    @Test fun ordersOfACustomerAreFilteredByEmailOnTheServer() = runTest {
        var email: String? = null
        val api = api { email = it.url.parameters["email"]; json("""{"items":[],"nextBefore":null}""") }
        assertIs<ApiResult.Ok<*>>(CustomersModel(api, models).orders(customer))
        assertEquals("ana@example.com", email)
    }

    @Test fun erasingACustomerAcceptsAnEmptyResponse() = runTest {
        val seen = mutableListOf<String>()
        val api = api { r ->
            seen += "${r.method.value} ${r.url.encodedPath}"
            if (r.method == HttpMethod.Delete) respond("", HttpStatusCode.NoContent) else json("""{"items":[],"nextBefore":null}""")
        }
        assertNull(CustomersModel(api, models).erase(customer))
        assertEquals("DELETE /api/v1/admin/customers/c1", seen.first())
    }

    @Test fun anUnconfirmedPaymentIsResolvedWithItsTransactionOrDeclaredNotCharged() = runTest {
        val bodies = mutableListOf<String>()
        val api = api { r ->
            if (r.method == HttpMethod.Post) { bodies += r.text; json("""{"id":"p1","checkoutId":"k1","orderId":"o1","amountCents":1150,"currency":"USD","status":"CAPTURED","sent":true,"transactionId":"PR-1","detail":null,"createdAt":"2026-12-22T10:00:00Z"}""") }
            else json("""{"items":[],"nextBefore":null}""")
        }
        val model = PaymentsModel(api, models)
        assertTrue(pending.needsAttention)
        assertEquals("Escribe el id de la transacción que aparece en tu pasarela", model.confirm(pending, " "))
        assertNull(model.confirm(pending, " PR-1 "))
        assertNull(model.markNotCharged(pending))
        assertEquals(listOf("""{"transactionId":"PR-1"}""", "{}"), bodies)
    }

    @Test fun theServerKeyIsSentOnlyWhenItChanges() = runTest {
        val bodies = mutableListOf<String>()
        val api = api { r -> if (r.method == HttpMethod.Put) bodies += r.text; if (r.url.encodedPath.endsWith("/nuvei")) json(account) else json("""{"items":[],"nextBefore":null}""") }
        val model = PaymentsModel(api, models)
        assertEquals("Escribe la clave de servidor", model.saveAccount(false, "S", "", "C", "K", "15", true))
        assertNull(model.saveAccount(true, "S", "secret", "C", "K", "15", true))
        assertNull(model.saveAccount(true, "S", "", "C", "K", "12,5", true))
        assertEquals("El IVA debe ser un porcentaje, por ejemplo 15", model.saveAccount(true, "S", "", "C", "K", "abc", true))
        assertTrue(bodies[0].contains("\"appKey\":\"secret\"") && bodies[0].contains("\"environment\":\"LIVE\""))
        assertFalse(bodies[1].contains("appKey\":") && bodies[1].contains("secret"))
        assertEquals("https://commerce.test/webhooks/nuvei/$ORG", model.webhookUrl(model.account.value!!))
    }

    @Test fun aServerWithoutNuveiExplainsWhy() = runTest {
        val api = api { json("""{"code":"conflict","message":"nuvei is not enabled in this deployment"}""", HttpStatusCode.Conflict) }
        assertEquals("El cobro con Nuvei todavía no está activado en el servidor de StuvCommerce", PaymentsModel(api, models).saveAccount(false, "S", "k", "C", "K", "15", true))
    }
}
