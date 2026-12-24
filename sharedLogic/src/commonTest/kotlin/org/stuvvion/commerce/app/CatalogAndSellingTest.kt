package org.stuvvion.commerce.app

import kotlin.test.assertNotNull
import org.stuvvion.commerce.app.state.SalesModel
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.stuvvion.commerce.app.auth.InMemoryTokenStore
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.commerce.Category
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.Discount
import org.stuvvion.commerce.app.commerce.DiscountKind
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.categoryTree
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.AppJson
import org.stuvvion.commerce.app.state.DiscountDraft
import org.stuvvion.commerce.app.state.DiscountState
import org.stuvvion.commerce.app.state.DiscountsModel
import org.stuvvion.commerce.app.state.InvoicingModel
import org.stuvvion.commerce.app.state.MailModel
import org.stuvvion.commerce.app.state.OptionDraft
import org.stuvvion.commerce.app.state.OrdersModel
import org.stuvvion.commerce.app.state.ProductDraft
import org.stuvvion.commerce.app.state.ProductsModel
import org.stuvvion.commerce.app.state.ShippingModel
import org.stuvvion.commerce.app.state.ShippingRateDraft
import org.stuvvion.commerce.app.state.StoreKeysModel
import org.stuvvion.commerce.app.state.VariantDraft
import org.stuvvion.commerce.app.state.stateAt

/** Con respuestas en el formato de `stuvcommerce/docs/api/openapi.json`. */
class CatalogAndSellingTest {
    private fun product(id: String, name: String = "Taza") = """{"id":"$id","slug":"taza","name":"$name","description":"","brand":null,"status":"ACTIVE","currency":"USD","options":[{"name":"Color","values":["Rojo","Azul"]}],
        "variants":[{"sku":"T-R","title":"Rojo","priceCents":1200,"compareAtCents":1500,"optionValues":["Rojo"],"imageUrl":null,"active":true},{"sku":"T-A","title":"Azul","priceCents":1350,"compareAtCents":null,"optionValues":["Azul"],"imageUrl":null,"active":false}],
        "images":[{"url":"https://cdn.example/taza.webp","alt":null}],"categoryIds":["c1"],"seoTitle":null,"seoDescription":null,"createdAt":"2026-12-22T10:00:00Z","updatedAt":"2026-12-22T10:00:00Z"}"""
    private val order = """{"id":"o1","status":"CONFIRMED","customerEmail":"ana@example.com","currency":"USD","subtotalCents":2400,"discountCents":240,"discountCode":"HOLA10","shippingCents":300,"shippingMethod":"Quito","totalCents":2460,"cancelReason":null,
        "lines":[{"sku":"T-R","name":"Taza · Rojo","quantity":2,"unitCents":1200}],"shipment":{"status":"CREATED","carrier":null,"tracking":null,"trackingUrl":null,"recipient":"Ana","line1":"Av. Quito 1","city":"Quito","postalCode":"170101","country":"EC","shippedAt":null,"deliveredAt":null},"createdAt":"2026-12-22T10:00:00Z"}"""

    private suspend fun TestScope.api(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): CommerceApi {
        val http = mockClient { if (it.url.encodedPath.endsWith("/login")) json("""{"accessToken":"${jwt()}","expiresIn":900}""") else handler(it) }
        return CommerceApi(testConfig, http, SessionManager(testConfig, http, InMemoryTokenStore()).also { it.signIn("a@b.ec", "x") })
    }
    private val HttpRequestData.text get() = (body as TextContent).text

    @Test fun changingOptionsKeepsWhatWasWritten() {
        val simple = ProductDraft(name = "Camiseta básica", variants = listOf(VariantDraft(sku = "CAM", price = "12.50")))
        val sizes = simple.withOptions(listOf(OptionDraft("Talla", "S, M")))
        assertEquals(listOf("CAM", "CAMISETA-BASICA-M"), sizes.variants.map { it.sku })
        assertEquals(listOf("12.50", "12.50"), sizes.variants.map { it.price })

        val priced = sizes.withVariant(1) { it.copy(sku = "CAM-M", price = "14.00") }
        assertEquals(listOf("12.50", "14.00", "12.50"), priced.withOptions(listOf(OptionDraft("Talla", "S, M, L"))).variants.map { it.price })
        assertEquals(listOf("S", "Mediana"), priced.withOptions(listOf(OptionDraft("Talla", "S, Mediana"))).variants.also { assertEquals("CAM-M", it[1].sku) }.map { it.title })
        val colors = priced.withOptions(listOf(OptionDraft("Talla", "S, M"), OptionDraft("Color", "Rojo, Azul")))
        assertEquals(listOf("S / Rojo", "S / Azul", "M / Rojo", "M / Azul"), colors.variants.map { it.title })
        assertEquals("14.00" to "CAM-M", colors.variants[2].let { it.price to it.sku })
        assertEquals(listOf("CAM"), sizes.withOptions(emptyList()).variants.map { it.sku })
    }

    @Test fun aProductIsCheckedBeforeSendingIt() {
        fun error(d: ProductDraft): String? { d.toSave { return it }; return null }
        val ok = ProductDraft(name = "Té", variants = listOf(VariantDraft(price = "3")))
        assertNull(error(ok))
        assertEquals("TE", ok.toSave { error(it) }.variants.single().sku)
        assertEquals("El nombre es obligatorio", error(ok.copy(name = " ")))
        assertEquals("Precio no válido (usa por ejemplo 12.50)", error(ok.withVariant(0) { it.copy(price = "gratis") }))
        assertEquals("El precio anterior debe ser mayor que el actual", error(ok.withVariant(0) { it.copy(compareAt = "2") }))
        assertEquals("Cada opción necesita un nombre y al menos un valor", error(ok.copy(options = listOf(OptionDraft("Talla", " , ")))))
        assertEquals("Un producto puede tener hasta 100 variantes", error(ok.withOptions(listOf(OptionDraft("N", (1..101).joinToString(","))))))
    }

    @Test fun productsAreSearchedAndPagedOnTheServerAndSavedWhole() = runTest {
        val seen = mutableListOf<String>()
        val api = api { r ->
            if (r.method == HttpMethod.Put) { seen += r.text; json(product("p1")) } else {
                seen += r.url.encodedQuery
                json("""{"items":[${product("p${r.url.parameters["page"]}")}],"nextPage":${if (r.url.parameters["page"] == "1") 2 else "null"}}""")
            }
        }
        val model = ProductsModel(api, backgroundScope)
        model.search("taza ")
        val first = model.state.first { it.items.isNotEmpty() }
        assertEquals("page=1&limit=50&query=taza", seen.single()); assertTrue(first.hasMore)
        model.loadMore()
        assertEquals(listOf("p1", "p2"), model.state.first { it.items.size == 2 }.also { assertFalse(it.hasMore) }.items.map { it.id })

        val p = first.items.single()
        assertEquals("USD 12.00 – 13.50" to "2 variantes", p.priceLabel() to p.variantLabel())
        assertNull(model.save(p, ProductDraft.of(p)) {})
        val sent = seen.first { it.startsWith("{") }
        for (part in listOf("\"compareAtCents\":1500", "\"optionValues\":[\"Azul\"]", "\"active\":false", "\"categoryIds\":[\"c1\"]", "\"slug\":\"taza\"", "taza.webp")) assertTrue(part in sent, part)
    }

    @Test fun categoriesAreShownAsATree() {
        val all = listOf(Category("b", null, "b", "Bebidas", position = 1), Category("t", "b", "t", "Té"), Category("a", null, "a", "Zapatos", position = 0), Category("c", "b", "c", "Café"))
        assertEquals(listOf("Zapatos" to 0, "Bebidas" to 0, "Café" to 1, "Té" to 1), categoryTree(all).map { (c, level) -> c.name to level })
    }

    @Test fun anOrderIsShippedAndRefunded() = runTest {
        val seen = mutableListOf<String>()
        val api = api { r ->
            when {
                r.method == HttpMethod.Get -> json("""{"items":[],"nextBefore":null}""")
                r.url.encodedPath.endsWith("/refund") -> { seen += r.text; json("""{"code":"conflict","message":"refund_not_confirmed"}""", HttpStatusCode.Conflict) }
                else -> { seen += r.text; json(order) }
            }
        }
        val o = AppJson.decodeFromString<Order>(order)
        assertTrue(o.toShip)
        val model = OrdersModel(api, backgroundScope)
        assertEquals("El enlace de seguimiento debe empezar por https://", model.ship(o, "", "", "servientrega.com/1", false))
        assertNull(model.ship(o, "Servientrega ", "123", "", false))
        assertTrue(model.refund(o, restock = true)!!.startsWith("La pasarela de pago no confirmó"))
        assertEquals(listOf("""{"delivered":false,"carrier":"Servientrega","tracking":"123"}""", """{"restock":true}"""), seen)
    }

    @Test fun shippingAndDiscountsAreCheckedBeforeSendingThem() = runTest {
        val seen = mutableListOf<String>()
        val api = api { r -> if (r.method == HttpMethod.Post) seen += r.text
            json(if (r.method == HttpMethod.Get) "[]" else if (r.url.encodedPath.endsWith("discounts")) """{"id":"d","code":"NAVIDAD","kind":"FIXED","amountCents":500,"currency":"USD","minSubtotalCents":0,"active":true,"used":0,"createdAt":"2026-12-22T10:00:00Z"}"""
                else """{"id":"s","name":"Quito","currency":"USD","priceCents":300,"active":true}""") }
        val shipping = ShippingModel(api, backgroundScope)
        assertEquals("Para elegir ciudades escribe un solo país", shipping.save(null, ShippingRateDraft("Quito", price = "3", countries = "", cities = "Quito")))
        assertNull(shipping.save(null, ShippingRateDraft("Quito", price = "3", freeFrom = "50", countries = "ec", cities = "Quito, Sangolquí", minDays = "1", maxDays = "2")))
        assertEquals("""{"name":"Quito","currency":"USD","priceCents":300,"freeFromCents":5000,"countries":["EC"],"cities":["Quito","Sangolquí"],"minDays":1,"maxDays":2,"active":true,"position":0}""", seen.single())

        val discounts = DiscountsModel(api, backgroundScope)
        assertEquals("El porcentaje va de 1 a 100, sin decimales", discounts.save(null, DiscountDraft("HOLA", value = "120")))
        assertEquals("Escribe las fechas como 2026-12-31", discounts.save(null, DiscountDraft("HOLA", value = "10", until = "31/12/2026")))
        assertNull(discounts.save(null, DiscountDraft("navidad", DiscountKind.FIXED, "5", from = "2026-12-24", until = "2026-12-24")))
        assertEquals("""{"code":"NAVIDAD","kind":"FIXED","amountCents":500,"currency":"USD","minSubtotalCents":0,"oncePerCustomer":false,"startsAt":"2026-12-24T05:00:00Z","endsAt":"2026-12-25T05:00:00Z","active":true}""", seen.last())
    }

    @Test fun aDiscountOnlyWorksOnItsDaysAndUses() {
        val d = AppJson.decodeFromString<Discount>("""{"id":"d","code":"X10","kind":"PERCENT","percent":10,"minSubtotalCents":0,"usageLimit":3,"startsAt":"2026-12-24T05:00:00Z","endsAt":"2026-12-25T05:00:00Z","active":true,"used":0}""")
        assertEquals("2026-12-24" to "2026-12-24", DiscountDraft.of(d).let { it.from to it.until })
        assertEquals(DiscountState.SCHEDULED, d.stateAt(Instant.parse("2026-12-24T04:59:59Z")))
        assertEquals(DiscountState.ACTIVE, d.stateAt(Instant.parse("2026-12-25T04:59:59Z")))
        assertEquals(DiscountState.EXPIRED, d.stateAt(Instant.parse("2026-12-25T05:00:00Z")))
        assertEquals(DiscountState.USED_UP, d.copy(used = 3).stateAt(Instant.parse("2026-12-24T06:00:00Z")))
        assertEquals(DiscountState.OFF, d.copy(active = false).stateAt(Instant.parse("2026-12-24T06:00:00Z")))
    }

    @Test fun aStoreKeyIsShownOnceAndRevokedKeysAreHidden() = runTest {
        val api = api { r ->
            when (r.method) {
                HttpMethod.Post -> json("""{"id":"k2","label":"Sitio","storeId":null,"key":"sck_abc"}""", HttpStatusCode.Created)
                HttpMethod.Delete -> respond("", HttpStatusCode.NoContent)
                else -> json("""[{"id":"k1","label":"Vieja","storeId":null,"createdAt":"2026-12-22T10:00:00Z","revokedAt":"2026-12-22T11:00:00Z"},{"id":"k2","label":"Sitio","storeId":null,"createdAt":"2026-12-22T10:00:00Z","revokedAt":null}]""")
            }
        }
        val model = StoreKeysModel(api, backgroundScope)
        var key = ""
        assertEquals("Escribe para qué es la clave", model.create(" ", null) {})
        assertNull(model.create("Sitio", "s1") { key = it.key })
        assertEquals("sck_abc", key)
        val listed = model.state.first { it.items.isNotEmpty() }.items
        assertEquals(listOf("k2"), listed.map { it.id })
        assertNull(model.revoke(listed.single()))
        assertTrue(api.storeKeys() is ApiResult.Ok)
        assertEquals(ProductStatus.DRAFT, ProductDraft().status)
    }

    @Test fun mailSettingsAreCheckedBeforeSaving() = runTest {
        var sent = ""
        val model = MailModel(api { r ->
            if (r.method == HttpMethod.Put) sent = r.text
            json("""{"available":true,"contactEmail":${if (sent.isEmpty()) "null" else "\"yo@tienda.ec\""},"senderName":null,"customerEmails":true,"merchantEmails":true}""")
        })
        assertNull(model.load())
        assertEquals("Escribe tu correo para recibir los pedidos nuevos", model.save("", "", true, true, true))
        assertEquals("El correo de contacto no es válido", model.save("yo@tienda", "", true, true, true))
        assertEquals("El nombre no puede llevar comillas ni los signos < >", model.save("yo@tienda.ec", "Mi <tienda>", true, true, true))
        assertEquals("", sent)
        assertNull(model.save(" yo@tienda.ec ", " ", true, true, true))
        assertTrue("\"contactEmail\":\"yo@tienda.ec\"" in sent && "\"customerEmails\":true" in sent, sent)
        assertTrue("\"cartReminders\":true" in sent, sent)
        assertEquals("yo@tienda.ec", model.state.value?.contactEmail)
    }

    @Test fun salesReportAsksForThePeriodAndDropsOldFiguresOnFailure() = runTest {
        var url = ""
        var fail = false
        val model = SalesModel(api { r ->
            url = r.url.toString()
            if (fail) json("""{"code":"invalid_input","message":"unknown time zone"}""", HttpStatusCode.BadRequest)
            else json("""{"from":"2026-12-18","to":"2026-12-24","zone":"America/Guayaquil","currencies":[{"currency":"USD","orders":1,"salesCents":2000,"refundedOrders":0,"refundedCents":0,"byDay":[{"date":"2026-12-24","orders":1,"salesCents":2000}],"topProducts":[{"sku":"CAFE","name":"Café","quantity":2,"amountCents":2000}]}]}""")
        })
        assertNull(model.load(7, "America/Guayaquil"))
        assertTrue("reports/sales?days=7" in url, url)
        assertEquals(2000, model.state.value?.currencies?.single()?.salesCents)
        fail = true
        assertNotNull(model.load(30, "Marte"))
        assertNull(model.state.value)
    }

    @Test fun invoicingNeedsAnEmissionPointAndAnOrderWithoutInvoiceIsNotAnError() = runTest {
        var sent = ""
        val api = api { r ->
            val path = r.url.encodedPath
            when {
                path.endsWith("/emission-points") -> json("""[{"id":"p1","label":"Mi tienda · 001-001"}]""")
                path.contains("/invoicing/orders/") -> json("""{"error":"not_found","message":"invoice not found"}""", HttpStatusCode.NotFound)
                else -> {
                    if (r.method == HttpMethod.Put) sent = r.text
                    json("""{"available":true,"enabled":${sent.isNotEmpty()},"emissionPointId":null,"vatPercent":15}""")
                }
            }
        }
        val model = InvoicingModel(api)
        assertNull(model.load(owner = true))
        assertEquals(listOf("p1"), model.points.value.map { it.id })
        assertEquals("Elige el punto de emisión", model.save(true, null, 15))
        assertEquals("", sent)
        assertNull(model.save(true, "p1", 15))
        assertTrue("\"emissionPointId\":\"p1\"" in sent, sent)
        val none = OrdersModel(api, backgroundScope).invoice(AppJson.decodeFromString<Order>(order))
        assertEquals(ApiResult.Ok(null), none)
    }
}
