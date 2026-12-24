package org.stuvvion.commerce.app

import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.Variant
import org.stuvvion.commerce.app.state.PosModel
import org.stuvvion.commerce.app.state.parseRates

class CounterTest {
    private val product = Product(id = "p1", slug = "taza", name = "Taza", status = ProductStatus.ACTIVE, currency = "USD", variants = listOf(Variant(sku = "T-1", priceCents = 1200)))

    @Test fun aSaleWithoutAnswerIsRetriedWithTheSameKey() = runTest {
        val keys = mutableListOf<String?>()
        var down = true
        val http = mockClient {
            val path = it.url.encodedPath
            when {
                path.endsWith("/login") -> json("""{"accessToken":"${jwt()}","expiresIn":900}""")
                path.endsWith("/pos/quote") -> json("""{"currency":"USD","subtotalCents":1200,"totalCents":1200,"amountDueCents":1200}""")
                else -> {
                    keys += it.headers["Idempotency-Key"]
                    if (down) json("""{"code":"error","message":"x"}""", HttpStatusCode.BadGateway)
                    else json("""{"id":"c1","status":"COMPLETED","orderId":"o1"}""", HttpStatusCode.Created)
                }
            }
        }
        val model = PosModel(CommerceApi(testConfig, http, SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") }))
        model.add(product, product.variants.single())
        model.add(product, product.variants.single())
        assertEquals(2, model.ticket.value.lines.single().quantity)
        assertNull(model.price())

        assertNotNull(model.sell("CASH").second)
        down = false
        assertEquals("o1", model.sell("CASH").first?.orderId)
        assertEquals(keys[0], keys[1])
        assertEquals(emptyList(), model.ticket.value.lines)

        model.add(product, product.variants.single())
        model.price()
        model.sell("CASH")
        assertNotEquals(keys[1], keys[2])
    }

    @Test fun displayRatesAreReadFromText() {
        assertEquals(mapOf("EUR" to 0.92, "COP" to 4100.0), parseRates("eur=0.92, COP=4100"))
        assertEquals(emptyMap(), parseRates(" "))
        assertNull(parseRates("EUR=cero"))
        assertNull(parseRates("EURO=1"))
    }
}
