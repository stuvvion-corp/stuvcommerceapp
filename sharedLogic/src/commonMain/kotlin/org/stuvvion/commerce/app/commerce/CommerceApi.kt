package org.stuvvion.commerce.app.commerce

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.get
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

    suspend fun stores(): ApiResult<List<Store>> = call { get("$base/stores", it) }
    suspend fun createStore(body: CreateStore): ApiResult<Store> = call { post("$base/stores", it) { json(body) } }
    suspend fun updateStore(id: String, body: UpdateStore): ApiResult<Store> = call { patch("$base/stores/$id", it) { json(body) } }

    suspend fun products(after: String? = null, limit: Int = 50): ApiResult<ProductPage> =
        call { get("$base/products", it) { parameter("limit", limit); if (after != null) parameter("after", after) } }
    suspend fun createProduct(body: CreateProduct): ApiResult<Product> = call { post("$base/products", it) { json(body) } }
    suspend fun updateProduct(sku: String, body: UpdateProduct): ApiResult<Product> = call { patch("$base/products/$sku", it) { json(body) } }

    suspend fun stock(sku: String): ApiResult<Stock> = call { get("$base/stock/$sku", it) }
    suspend fun setStock(sku: String, onHand: Long): ApiResult<Stock> = call { put("$base/stock/$sku", it) { json(SetStock(onHand)) } }

    suspend fun orders(before: String? = null, limit: Int = 50, email: String? = null): ApiResult<OrderPage> =
        call { get("$base/orders", it) { parameter("limit", limit); if (before != null) parameter("before", before); if (email != null) parameter("email", email) } }

    suspend fun customers(before: String? = null, limit: Int = 50): ApiResult<CustomerPage> =
        call { get("$base/customers", it) { parameter("limit", limit); if (before != null) parameter("before", before) } }
    suspend fun customer(id: String): ApiResult<CustomerDetail> = call { get("$base/customers/$id", it) }
    suspend fun updateCustomer(id: String, body: UpdateCustomer): ApiResult<Customer> = call { patch("$base/customers/$id", it) { json(body) } }
    suspend fun eraseCustomer(id: String): ApiResult<Unit> = call { token -> http.delete("$base/customers/$id") { bearerAuth(token) } }

    suspend fun payments(before: String? = null, limit: Int = 50): ApiResult<PaymentPage> =
        call { get("$base/payments", it) { parameter("limit", limit); if (before != null) parameter("before", before) } }
    suspend fun resolvePayment(id: String, body: ResolvePayment): ApiResult<Payment> = call { post("$base/payments/$id/resolve", it) { json(body) } }
    suspend fun nuveiAccount(): ApiResult<NuveiAccount> = call { get("$base/payments/nuvei", it) }
    suspend fun saveNuveiAccount(body: SaveNuveiAccount): ApiResult<NuveiAccount> = call { put("$base/payments/nuvei", it) { json(body) } }
    /** Solo el propietario. [period]: `24h`, `7d` o `30d`. */
    suspend fun observability(period: String): ApiResult<ObservabilityOverview> = call { get("$base/observability/overview", it) { parameter("period", period) } }
    suspend fun requests(period: String, status: String? = null, before: Long? = null, limit: Int = 50): ApiResult<RequestPage> =
        call { get("$base/observability/requests", it) { parameter("period", period); parameter("limit", limit); if (status != null) parameter("status", status); if (before != null) parameter("before", before) } }
    /** URL que el comercio registra en Nuvei para recibir los avisos de pago. */
    fun webhookUrl(account: NuveiAccount): String = config.commerce + account.webhookPath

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
