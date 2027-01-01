package org.stuvvion.commerce.app.commerce

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.stuvvion.commerce.app.auth.SessionManager
import org.stuvvion.commerce.app.core.ApiError
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.AppConfig
import org.stuvvion.commerce.app.core.safeCall

/** API del comerciante de StuvCommerce (`/api/v1/admin`). El tenant sale del JWT; la app nunca envía `org_id`. */
class CommerceApi(private val config: AppConfig, private val http: HttpClient, private val session: SessionManager) {
    private val base get() = "${config.commerce}/api/v1/admin"

    /** Organización de la cuenta (Management), para el selector de equipos. */
    suspend fun team(): ApiResult<Team> = call { get("${config.managementUrl.trimEnd('/')}/api/v1/tenant/me", it) }

    suspend fun stores(): ApiResult<List<Store>> = call { get("$base/stores", it) }
    suspend fun createStore(body: CreateStore): ApiResult<Store> = call { post("$base/stores", it) { json(body) } }
    suspend fun updateStore(id: String, body: UpdateStore): ApiResult<Store> = call { patch("$base/stores/$id", it) { json(body) } }

    suspend fun products(query: String = "", status: ProductStatus? = null, page: Int = 1, limit: Int = 50): ApiResult<ProductPage> =
        call { get("$base/products", it) { parameter("page", page); parameter("limit", limit); if (query.isNotBlank()) parameter("query", query.trim()); if (status != null) parameter("status", status.name) } }
    suspend fun createProduct(body: SaveProduct): ApiResult<Product> = call { post("$base/products", it) { json(body) } }
    suspend fun saveProduct(id: String, body: SaveProduct): ApiResult<Product> = call { put("$base/products/$id", it) { json(body) } }
    suspend fun setProductStatus(id: String, status: ProductStatus): ApiResult<Product> = call { patch("$base/products/$id", it) { json(SetProductStatus(status)) } }

    /** Sube una foto (JPEG, PNG o WebP, hasta 5 MB) y devuelve su dirección https. */
    suspend fun uploadPhoto(bytes: ByteArray): ApiResult<UploadedPhoto> =
        call { post("$base/photos", it) { contentType(ContentType.Application.OctetStream); setBody(bytes) } }

    suspend fun categories(): ApiResult<List<Category>> = call { get("$base/categories", it) }
    suspend fun createCategory(body: SaveCategory): ApiResult<Category> = call { post("$base/categories", it) { json(body) } }
    suspend fun saveCategory(id: String, body: SaveCategory): ApiResult<Category> = call { put("$base/categories/$id", it) { json(body) } }
    suspend fun deleteCategory(id: String): ApiResult<Unit> = call { token -> http.delete("$base/categories/$id") { bearerAuth(token) } }

    suspend fun shippingRates(): ApiResult<List<ShippingRate>> = call { get("$base/shipping-rates", it) }
    suspend fun createShippingRate(body: SaveShippingRate): ApiResult<ShippingRate> = call { post("$base/shipping-rates", it) { json(body) } }
    suspend fun saveShippingRate(id: String, body: SaveShippingRate): ApiResult<ShippingRate> = call { put("$base/shipping-rates/$id", it) { json(body) } }

    suspend fun discounts(): ApiResult<List<Discount>> = call { get("$base/discounts", it) }
    suspend fun createDiscount(body: SaveDiscount): ApiResult<Discount> = call { post("$base/discounts", it) { json(body) } }
    suspend fun saveDiscount(id: String, body: SaveDiscount): ApiResult<Discount> = call { put("$base/discounts/$id", it) { json(body) } }

    suspend fun storeKeys(): ApiResult<List<StoreKey>> = call { get("$base/store-keys", it) }
    suspend fun createStoreKey(label: String, storeId: String?): ApiResult<CreatedStoreKey> = call { post("$base/store-keys", it) { json(CreateStoreKey(label, storeId)) } }
    suspend fun mailSettings(): ApiResult<MailSettings> = call { get("$base/mail-settings", it) }
    suspend fun saveMailSettings(body: SaveMailSettings): ApiResult<MailSettings> = call { put("$base/mail-settings", it) { json(body) } }
    suspend fun invoicing(): ApiResult<InvoicingSettings> = call { get("$base/invoicing", it) }
    suspend fun saveInvoicing(body: SaveInvoicing): ApiResult<InvoicingSettings> = call { put("$base/invoicing", it) { json(body) } }
    suspend fun emissionPoints(): ApiResult<List<EmissionPoint>> = call { get("$base/invoicing/emission-points", it) }
    /** 404: el pedido no lleva factura. */
    suspend fun orderInvoice(orderId: String): ApiResult<OrderInvoice> = call { get("$base/invoicing/orders/$orderId", it) }
    suspend fun retryInvoice(orderId: String): ApiResult<OrderInvoice> = call { post("$base/invoicing/orders/$orderId/retry", it) {} }
    suspend fun revokeStoreKey(id: String): ApiResult<Unit> = call { token -> http.delete("$base/store-keys/$id") { bearerAuth(token) } }

    suspend fun stock(sku: String): ApiResult<Stock> = call { get("$base/stock/$sku", it) }
    suspend fun setStock(sku: String, onHand: Long): ApiResult<Stock> = call { put("$base/stock/$sku", it) { json(SetStock(onHand)) } }

    suspend fun orders(before: String? = null, limit: Int = 50, email: String? = null): ApiResult<OrderPage> =
        call { get("$base/orders", it) { parameter("limit", limit); if (before != null) parameter("before", before); if (email != null) parameter("email", email) } }
    suspend fun salesReport(days: Int, zone: String): ApiResult<SalesReport> = call { get("$base/reports/sales", it) { parameter("days", days); parameter("zone", zone) } }
    suspend fun updateShipment(orderId: String, body: UpdateShipment): ApiResult<Order> = call { put("$base/orders/$orderId/shipment", it) { json(body) } }
    suspend fun refund(orderId: String, restock: Boolean): ApiResult<Order> = call { post("$base/orders/$orderId/refund", it) { json(Refund(restock)) } }

    suspend fun customers(before: String? = null, limit: Int = 50): ApiResult<CustomerPage> =
        call { get("$base/customers", it) { parameter("limit", limit); if (before != null) parameter("before", before) } }
    suspend fun customer(id: String): ApiResult<CustomerDetail> = call { get("$base/customers/$id", it) }
    suspend fun updateCustomer(id: String, body: UpdateCustomer): ApiResult<Customer> = call { patch("$base/customers/$id", it) { json(body) } }
    suspend fun eraseCustomer(id: String): ApiResult<Unit> = call { token -> http.delete("$base/customers/$id") { bearerAuth(token) } }

    suspend fun payments(before: String? = null, limit: Int = 50): ApiResult<PaymentPage> =
        call { get("$base/payments", it) { parameter("limit", limit); if (before != null) parameter("before", before) } }
    suspend fun resolvePayment(id: String, body: ResolvePayment): ApiResult<Payment> = call { post("$base/payments/$id/resolve", it) { json(body) } }
    suspend fun integrations(): ApiResult<List<GatewayIntegration>> = call { get("$base/integrations", it) }
    suspend fun saveIntegration(provider: String, body: SaveIntegration): ApiResult<GatewayIntegration> = call { put("$base/integrations/$provider", it) { json(body) } }
    suspend fun nuveiAccount(): ApiResult<NuveiAccount> = call { get("$base/payments/nuvei", it) }
    suspend fun saveNuveiAccount(body: SaveNuveiAccount): ApiResult<NuveiAccount> = call { put("$base/payments/nuvei", it) { json(body) } }
    /** Solo el propietario. [period]: `24h`, `7d` o `30d`. */
    suspend fun observability(period: String): ApiResult<ObservabilityOverview> = call { get("$base/observability/overview", it) { parameter("period", period) } }
    suspend fun requests(period: String, status: String? = null, before: Long? = null, limit: Int = 50): ApiResult<RequestPage> =
        call { get("$base/observability/requests", it) { parameter("period", period); parameter("limit", limit); if (status != null) parameter("status", status); if (before != null) parameter("before", before) } }
    /** URL que el comercio registra en Nuvei para recibir los avisos de pago. */
    fun webhookUrl(account: NuveiAccount): String = config.commerce + account.webhookPath

    suspend fun giftCards(): ApiResult<List<GiftCard>> = call { get("$base/gift-cards", it) }
    suspend fun issueGiftCard(body: IssueGiftCard): ApiResult<GiftCard> = call { post("$base/gift-cards", it) { json(body) } }
    suspend fun setGiftCardActive(id: String, active: Boolean): ApiResult<GiftCard> = call { put("$base/gift-cards/$id/status", it) { json(GiftCardStatus(active)) } }
    suspend fun posQuote(body: PosQuoteRequest): ApiResult<Quote> = call { post("$base/pos/quote", it) { json(body) } }
    suspend fun posSale(key: String, body: PosSaleRequest): ApiResult<CheckoutView> = call { post("$base/pos/sales", it) { header("Idempotency-Key", key); json(body) } }
    suspend fun trade(customerId: String): ApiResult<TradeStatement> = call { get("$base/customers/$customerId/trade", it) }
    suspend fun saveTrade(customerId: String, body: TradeAccount): ApiResult<TradeStatement> = call { put("$base/customers/$customerId/trade", it) { json(body) } }
    suspend fun settleCharge(ref: String): ApiResult<AccountCharge> = call { post("$base/customers/charges/$ref/settle", it) {} }

    private fun HttpRequestBuilder.json(body: Any) { contentType(ContentType.Application.Json); setBody(body) }

    private suspend fun get(url: String, token: String, b: HttpRequestBuilder.() -> Unit = {}) = http.get(url) { bearerAuth(token); b() }
    private suspend fun post(url: String, token: String, b: HttpRequestBuilder.() -> Unit) = http.post(url) { bearerAuth(token); b() }
    private suspend fun patch(url: String, token: String, b: HttpRequestBuilder.() -> Unit) = http.patch(url) { bearerAuth(token); b() }
    private suspend fun put(url: String, token: String, b: HttpRequestBuilder.() -> Unit) = http.put(url) { bearerAuth(token); b() }

    /** Adjunta el token; ante 401 refresca una vez y reintenta. */
    private suspend inline fun <reified T> call(crossinline request: suspend (String) -> HttpResponse): ApiResult<T> {
        val token = session.accessToken() ?: return ApiResult.Failure(ApiError(401, "unauthorized", "not signed in"))
        val first = safeCall<T> { request(token) }
        if (first is ApiResult.Failure && first.error.isUnauthorized) {
            val fresh = session.onUnauthorized() ?: return first
            return safeCall { request(fresh) }
        }
        return first
    }
}

@kotlinx.serialization.Serializable
data class Team(val organizationName: String? = null)
