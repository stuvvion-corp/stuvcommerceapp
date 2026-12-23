package org.stuvvion.commerce.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.commerce.CheckoutTotals
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.formatDuration
import org.stuvvion.commerce.app.commerce.reasonText
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.ObservabilityModel
import org.stuvvion.commerce.app.state.RequestFilter

/** Con respuestas en el formato de `stuvcommerce/docs/api/openapi.json`. */
class ObservabilityTest {
    private val overview = """{"period":"7d","from":"2026-12-15T10:00:00Z","attention":{"paymentsReady":true,"stuckCheckouts":0,"unconfirmedPayments":0,"paymentsInReview":0},
        "checkouts":{"total":3,"completed":1,"failed":1,"underReview":1,"inProgress":0},"previousCheckouts":{"total":0,"completed":0,"failed":0,"underReview":0,"inProgress":0},
        "duration":{"p50Ms":850,"p95Ms":null},"series":[{"at":"2026-12-15T05:00:00Z","total":3,"completed":1,"failed":1}],"failures":[{"reason":"payment_declined","count":1}],
        "payments":{"captured":1,"declined":1,"refunded":0},"declines":[],"notices":{"accepted":0,"rejected":0,"retried":0,"lastAcceptedAt":null},
        "api":{"requests":2,"errors4xx":0,"errors5xx":0,"p50Ms":4,"p95Ms":9,"routes":[]}}"""
    private fun request(id: Long) = """{"id":$id,"requestId":"r$id","method":"GET","route":"/store/v1/products","status":200,"durationMs":4,"errorCode":null,"userAgent":null,"createdAt":"2026-12-22T10:00:00Z"}"""

    @Test fun olderRequestsAreAppendedAndAFilterStartsOver() = runTest {
        val seen = mutableListOf<String>()
        val http = mockClient { r ->
            when {
                r.url.encodedPath.endsWith("/login") -> json("""{"accessToken":"${jwt()}","expiresIn":900}""")
                r.url.encodedPath.endsWith("/overview") -> json(overview)
                else -> { seen += "${r.url.parameters["status"]}/${r.url.parameters["before"]}"; if (r.url.parameters["before"] == null) json("""{"items":[${request(9)}],"nextBefore":9}""") else json("""{"items":[${request(8)}],"nextBefore":null}""") }
            }
        }
        val model = ObservabilityModel(CommerceApi(testConfig, http, SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") }), backgroundScope)
        model.refresh()
        assertEquals(listOf(9L), model.state.first { !it.loading }.requests.map { it.id })
        model.more()
        assertEquals(listOf(9L, 8L), model.state.first { !it.loading }.requests.map { it.id })
        model.filter(RequestFilter.ServerErrors)
        assertEquals(listOf(9L), model.state.first { !it.loading }.requests.map { it.id })
        assertEquals(listOf("null/null", "null/9", "5xx/null"), seen)
        assertEquals(50, model.state.value.overview?.checkouts?.completionRate)
    }

    @Test fun figuresAreReadable() {
        assertNull(CheckoutTotals(2, 0, 0, 0, 2).completionRate)
        assertEquals("Sin existencias (CAFE)", reasonText("out_of_stock:CAFE"))
        assertEquals("Fondos insuficientes: intente luego", reasonText("Fondos insuficientes: intente luego"))
        assertEquals(listOf("850 ms", "2.3 s"), listOf(850L, 2340L).map(::formatDuration))
        assertEquals("2026-12-21 23:40", localTime("2026-12-22T04:40:10.123Z"))
    }
}
