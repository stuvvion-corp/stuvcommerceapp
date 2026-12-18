package org.stuvvion.commerce.app.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.CreateProduct
import org.stuvvion.commerce.app.commerce.CreateStore
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.Store
import org.stuvvion.commerce.app.commerce.UpdateProduct
import org.stuvvion.commerce.app.commerce.UpdateStore
import org.stuvvion.commerce.app.commerce.parseMoney
import org.stuvvion.commerce.app.core.ApiResult

/** Estado de una lista: los datos anteriores se conservan mientras se recarga o si falla la recarga. */
data class ListState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val notice: String? = null,
) {
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty()
}

abstract class ListModel<T>(protected val scope: CoroutineScope) {
    protected val _state = MutableStateFlow(ListState<T>())
    val state: StateFlow<ListState<T>> = _state.asStateFlow()

    protected abstract suspend fun fetch(): ApiResult<List<T>>
    protected abstract fun matches(item: T, query: String): Boolean

    fun refresh() = scope.launch {
        _state.update { it.copy(loading = true, error = null) }
        when (val r = fetch()) {
            is ApiResult.Ok -> _state.update { it.copy(items = r.value, loading = false) }
            is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.userMessage()) }
        }
    }

    fun search(q: String) = _state.update { it.copy(query = q) }
    fun dismissNotice() = _state.update { it.copy(notice = null) }
    fun visible(s: ListState<T> = state.value): List<T> = if (s.query.isBlank()) s.items else s.items.filter { matches(it, s.query.trim().lowercase()) }

    /** Ejecuta una escritura y recarga. Devuelve el error para mostrarlo en el formulario (null = éxito). */
    protected suspend fun <R> write(okNotice: String, op: suspend () -> ApiResult<R>): String? = when (val r = op()) {
        is ApiResult.Ok -> { _state.update { it.copy(notice = okNotice) }; refresh(); null }
        is ApiResult.Failure -> r.error.userMessage()
    }
}

class StoresModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Store>(scope) {
    override suspend fun fetch() = api.stores()
    override fun matches(item: Store, query: String) = item.name.lowercase().contains(query) || item.code.contains(query)

    suspend fun create(code: String, name: String, currency: String, locale: String, timezone: String): String? {
        if (code.isBlank() || name.isBlank()) return "El código y el nombre son obligatorios"
        return write("Tienda creada") { api.createStore(CreateStore(code.trim(), name.trim(), currency.trim(), locale.trim(), timezone.trim())) }
    }
    suspend fun setActive(store: Store, active: Boolean): String? =
        write(if (active) "Tienda activada" else "Tienda desactivada") { api.updateStore(store.id, UpdateStore(active = active)) }
}

class ProductsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Product>(scope) {
    /** El backend pagina por cursor; el panel carga hasta 1.000 productos y filtra en cliente (búsqueda en servidor: pendiente del API). */
    override suspend fun fetch(): ApiResult<List<Product>> {
        val all = mutableListOf<Product>()
        var after: String? = null
        repeat(5) {
            when (val r = api.products(after, 200)) {
                is ApiResult.Failure -> return r
                is ApiResult.Ok -> { all += r.value.items; after = r.value.nextAfter ?: return ApiResult.Ok(all) }
            }
        }
        return ApiResult.Ok(all)
    }
    override fun matches(item: Product, query: String) = item.name.lowercase().contains(query) || item.sku.lowercase().contains(query)

    suspend fun create(sku: String, name: String, price: String, currency: String): String? {
        val cents = parseMoney(price) ?: return "Precio no válido (usa por ejemplo 12.50)"
        if (sku.isBlank() || name.isBlank()) return "El SKU y el nombre son obligatorios"
        return write("Producto creado") { api.createProduct(CreateProduct(sku.trim(), name.trim(), cents, currency.trim())) }
    }
    suspend fun setActive(p: Product, active: Boolean): String? =
        write(if (active) "Producto publicado" else "Producto ocultado") { api.updateProduct(p.sku, UpdateProduct(active = active)) }
}

class OrdersModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Order>(scope) {
    override suspend fun fetch(): ApiResult<List<Order>> = when (val r = api.orders(limit = 100)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.items)
        is ApiResult.Failure -> r
    }
    override fun matches(item: Order, query: String) = item.customerEmail.lowercase().contains(query) || item.id.startsWith(query) || item.status.lowercase().contains(query)
}

/** Indicadores del resumen calculados de los últimos pedidos (analítica real: pendiente del backend, Documento Maestro §3.15). */
data class Summary(val orders: Int, val confirmed: Int, val revenueCents: Long, val currency: String?, val averageCents: Long)

fun summarize(orders: List<Order>): Summary {
    val ok = orders.filter { it.status == "CONFIRMED" }
    val currency = ok.groupBy { it.currency }.maxByOrNull { it.value.size }?.key
    val revenue = ok.filter { it.currency == currency }.sumOf { it.totalCents }
    val n = ok.count { it.currency == currency }
    return Summary(orders.size, ok.size, revenue, currency, if (n == 0) 0 else revenue / n)
}
