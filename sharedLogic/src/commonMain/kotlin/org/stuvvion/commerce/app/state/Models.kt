package org.stuvvion.commerce.app.state

import org.stuvvion.commerce.app.commerce.parseMoney
import org.stuvvion.commerce.app.commerce.TradeAccount
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.Category
import org.stuvvion.commerce.app.commerce.CreateStore
import org.stuvvion.commerce.app.commerce.Customer
import org.stuvvion.commerce.app.commerce.CustomerDetail
import org.stuvvion.commerce.app.commerce.GatewayIntegration
import org.stuvvion.commerce.app.commerce.NuveiAccount
import org.stuvvion.commerce.app.commerce.SaveIntegration
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.OrderInvoice
import org.stuvvion.commerce.app.commerce.Payment
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.ResolvePayment
import org.stuvvion.commerce.app.commerce.SaveCategory
import org.stuvvion.commerce.app.commerce.SaveNuveiAccount
import org.stuvvion.commerce.app.commerce.Stock
import org.stuvvion.commerce.app.commerce.Store
import org.stuvvion.commerce.app.commerce.UpdateCustomer
import org.stuvvion.commerce.app.commerce.UpdateShipment
import org.stuvvion.commerce.app.commerce.UpdateStore
import org.stuvvion.commerce.app.core.ApiResult

/** Estado de una lista: los datos anteriores se conservan mientras se recarga o si falla la recarga. */
data class ListState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val query: String = "",
    val notice: String? = null,
    /** Quedan más en el servidor. */
    val hasMore: Boolean = false,
) {
    val isEmpty: Boolean get() = !loading && error == null && items.isEmpty()
}

abstract class ListModel<T>(protected val scope: CoroutineScope) {
    protected val _state = MutableStateFlow(ListState<T>())
    val state: StateFlow<ListState<T>> = _state.asStateFlow()

    protected abstract suspend fun fetch(): ApiResult<List<T>>
    protected abstract fun matches(item: T, query: String): Boolean
    protected open val hasMore: Boolean get() = false
    protected var loading: Job? = null

    /** La última recarga manda: una respuesta anterior que llegue tarde no la pisa. */
    fun refresh(wait: Duration = Duration.ZERO) {
        loading?.cancel()
        loading = scope.launch {
            delay(wait)
            _state.update { it.copy(loading = true, error = null) }
            when (val r = fetch()) {
                is ApiResult.Ok -> _state.update { it.copy(items = r.value, loading = false, hasMore = hasMore) }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.userMessage()) }
            }
        }
    }

    open fun search(q: String) { _state.update { it.copy(query = q) } }
    fun dismissNotice() = _state.update { it.copy(notice = null) }
    fun visible(s: ListState<T> = state.value): List<T> = if (s.query.isBlank()) s.items else s.items.filter { matches(it, s.query.trim().lowercase()) }

    /** Ejecuta una escritura y recarga. Devuelve el error para mostrarlo en el formulario (null = éxito). */
    protected suspend fun <R> write(okNotice: String, conflict: String? = null, op: suspend () -> ApiResult<R>): String? = when (val r = op()) {
        is ApiResult.Ok -> { _state.update { it.copy(notice = okNotice) }; refresh(); null }
        is ApiResult.Failure -> if (conflict != null && r.error.status == 409) conflict else r.error.userMessage()
    }
}

class StoresModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Store>(scope) {
    override suspend fun fetch() = api.stores()
    override fun matches(item: Store, query: String) = item.name.lowercase().contains(query) || item.code.contains(query)

    suspend fun create(code: String, name: String, currency: String, locale: String, timezone: String): String? {
        if (code.isBlank() || name.isBlank()) return "El código y el nombre son obligatorios"
        return write("Tienda creada") { api.createStore(CreateStore(code.trim(), name.trim(), currency.trim(), locale.trim(), timezone.trim())) }
    }
    suspend fun setRates(store: Store, text: String): String? {
        val rates = parseRates(text) ?: return "Escribe cada tasa como EUR=0.92, separadas por comas"
        return write("Monedas guardadas", conflict = "La tienda cambió mientras tanto") { api.updateStore(store.id, UpdateStore(displayRates = rates)) }
    }
    suspend fun setActive(store: Store, active: Boolean): String? =
        write(if (active) "Tienda activada" else "Tienda desactivada") { api.updateStore(store.id, UpdateStore(active = active)) }
}

class ProductsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Product>(scope) {
    private val _status = MutableStateFlow<ProductStatus?>(null)
    val status: StateFlow<ProductStatus?> = _status.asStateFlow()
    private var next: Int? = null
    override val hasMore: Boolean get() = next != null

    override suspend fun fetch(): ApiResult<List<Product>> = page(1)
    private suspend fun page(n: Int): ApiResult<List<Product>> = when (val r = api.products(state.value.query, status.value, n)) {
        is ApiResult.Ok -> { next = r.value.nextPage; ApiResult.Ok(r.value.items) }
        is ApiResult.Failure -> r
    }
    /** Busca el servidor: en la lista solo está lo cargado. */
    override fun matches(item: Product, query: String) = true
    override fun search(q: String) { super.search(q); refresh(300.milliseconds) }
    fun filter(status: ProductStatus?) { _status.update { status }; refresh() }

    fun loadMore() {
        val n = next ?: return
        if (loading?.isActive == true) return
        loading = scope.launch {
            _state.update { it.copy(loading = true, error = null) }
            when (val r = page(n)) {
                is ApiResult.Ok -> _state.update { s -> s.copy(items = (s.items + r.value).distinctBy { it.id }, loading = false, hasMore = hasMore) }
                is ApiResult.Failure -> _state.update { it.copy(loading = false, error = r.error.userMessage()) }
            }
        }
    }

    /** Sube una foto elegida por la persona. Devuelve la dirección, o el motivo por el que no se pudo. */
    suspend fun uploadPhoto(bytes: ByteArray): Pair<String?, String?> {
        if (bytes.isEmpty()) return null to "No se pudo leer una de las fotos."
        return when (val r = api.uploadPhoto(bytes)) {
            is ApiResult.Ok -> r.value.url to null
            is ApiResult.Failure -> null to when (r.error.status) {
                400, 413 -> "La foto debe ser JPG, PNG o WebP de hasta 5 MB."
                503 -> "Este servidor todavía no admite subir fotos. Pega la dirección https de la foto."
                else -> r.error.userMessage()
            }
        }
    }

    suspend fun save(product: Product?, draft: ProductDraft, onSaved: (Product) -> Unit): String? {
        val body = draft.toSave { return it }
        return write(if (product == null) "Producto creado" else "Producto guardado", conflict = "Otro producto ya usa ese SKU o esa dirección") {
            (if (product == null) api.createProduct(body) else api.saveProduct(product.id, body)).also { r -> r.getOrNull()?.let(onSaved) }
        }
    }
    suspend fun setStatus(p: Product, status: ProductStatus): String? = write(
        when (status) { ProductStatus.ACTIVE -> "Producto publicado"; ProductStatus.DRAFT -> "Producto oculto"; ProductStatus.ARCHIVED -> "Producto archivado" },
    ) { api.setProductStatus(p.id, status) }

    suspend fun stock(p: Product): ApiResult<List<Stock>> = ApiResult.Ok(p.variants.map { v -> when (val r = api.stock(v.sku)) { is ApiResult.Ok -> r.value; is ApiResult.Failure -> return r } })
    /** [units]: SKU → unidades en total. */
    suspend fun setStock(units: Map<String, String>): String? {
        val clean = units.mapValues { (_, v) -> v.trim().toLongOrNull()?.takeIf { it >= 0 } ?: return "Escribe números enteros, 0 o más" }
        for ((sku, onHand) in clean) {
            val r = api.setStock(sku, onHand)
            if (r is ApiResult.Failure) return if (r.error.status == 409) "$sku tiene más unidades reservadas en compras en curso que las que indicas" else r.error.userMessage()
        }
        _state.update { it.copy(notice = "Existencias actualizadas") }
        return null
    }
}

class CategoriesModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Category>(scope) {
    override suspend fun fetch() = api.categories()
    override fun matches(item: Category, query: String) = item.name.lowercase().contains(query)

    suspend fun save(category: Category?, name: String, parentId: String?): String? {
        if (name.isBlank()) return "El nombre es obligatorio"
        val body = SaveCategory(name.trim(), category?.slug, parentId, category?.description.orEmpty(), category?.imageUrl, category?.position ?: 0)
        return write("Categoría guardada", conflict = "Ya existe una categoría con ese nombre") { if (category == null) api.createCategory(body) else api.saveCategory(category.id, body) }
    }
    suspend fun delete(c: Category): String? = write("Categoría borrada", conflict = "Tiene subcategorías: muévelas o bórralas antes") { api.deleteCategory(c.id) }
}

class OrdersModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Order>(scope) {
    override suspend fun fetch(): ApiResult<List<Order>> = when (val r = api.orders(limit = 100)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.items)
        is ApiResult.Failure -> r
    }
    override fun matches(item: Order, query: String) = item.customerEmail.lowercase().contains(query) || item.id.startsWith(query) || item.status.lowercase().contains(query)

    suspend fun ship(o: Order, carrier: String, tracking: String, trackingUrl: String, delivered: Boolean): String? {
        val url = trackingUrl.trim()
        if (url.isNotEmpty() && !url.startsWith("https://") && !url.startsWith("http://")) return "El enlace de seguimiento debe empezar por https://"
        return write(if (delivered) "Pedido marcado como entregado" else "Envío guardado", conflict = "El pedido cambió mientras tanto. Vuelve a abrirlo.") {
            api.updateShipment(o.id, UpdateShipment(delivered, carrier.trim().ifEmpty { null }, tracking.trim().ifEmpty { null }, url.ifEmpty { null }))
        }
    }
    /** La factura del pedido; null si no lleva. */
    suspend fun invoice(o: Order): ApiResult<OrderInvoice?> = when (val r = api.orderInvoice(o.id)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value)
        is ApiResult.Failure -> if (r.error.status == 404) ApiResult.Ok(null) else r
    }
    suspend fun retryInvoice(o: Order): ApiResult<OrderInvoice> = api.retryInvoice(o.id)

    /** Devuelve el importe completo por la pasarela con la que se pagó. */
    suspend fun refund(o: Order, restock: Boolean): String? =
        write("Pedido reembolsado", conflict = "La pasarela de pago no confirmó el reembolso. El pedido no ha cambiado: inténtalo más tarde.") { api.refund(o.id, restock) }
}

class CustomersModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Customer>(scope) {
    override suspend fun fetch(): ApiResult<List<Customer>> {
        val all = mutableListOf<Customer>()
        var before: String? = null
        repeat(5) {
            when (val r = api.customers(before, 200)) {
                is ApiResult.Failure -> return r
                is ApiResult.Ok -> { all += r.value.items; before = r.value.nextBefore ?: return ApiResult.Ok(all) }
            }
        }
        return ApiResult.Ok(all)
    }
    override fun matches(item: Customer, query: String) = item.email.contains(query) || item.name.lowercase().contains(query)

    suspend fun detail(c: Customer): ApiResult<CustomerDetail> = api.customer(c.id)
    suspend fun orders(c: Customer): ApiResult<List<Order>> = when (val r = api.orders(limit = 20, email = c.email)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.items)
        is ApiResult.Failure -> r
    }
    suspend fun update(c: Customer, name: String, phone: String): String? {
        if (name.isBlank()) return "El nombre es obligatorio"
        return write("Cliente actualizado") { api.updateCustomer(c.id, UpdateCustomer(name.trim(), phone.trim())) }
    }
    suspend fun erase(c: Customer): String? = write("Datos personales borrados") { api.eraseCustomer(c.id) }

    suspend fun trade(c: Customer) = api.trade(c.id)
    suspend fun saveTrade(c: Customer, company: String, currency: String, discount: String, days: String, limit: String): String? {
        if (company.isBlank()) return "Escribe la razón social"
        val percent = discount.trim().toIntOrNull()?.takeIf { it in 0..90 } ?: return "El descuento va de 0 a 90"
        val term = days.trim().toIntOrNull()?.takeIf { it in 0..180 } ?: return "Los días de crédito van de 0 a 180"
        val cents = parseMoney(limit) ?: return "El cupo no es un importe válido"
        return write("Condiciones guardadas", conflict = "El cliente necesita una cuenta en la tienda") { api.saveTrade(c.id, TradeAccount(company.trim(), currency, percent, term, cents)) }
    }
    suspend fun settle(c: Customer, ref: String) = when (val r = api.settleCharge(ref)) {
        is ApiResult.Ok -> api.trade(c.id)
        is ApiResult.Failure -> r
    }
}

class PaymentsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Payment>(scope) {
    private val _account = MutableStateFlow<NuveiAccount?>(null)
    val account: StateFlow<NuveiAccount?> = _account.asStateFlow()

    override suspend fun fetch(): ApiResult<List<Payment>> = when (val r = api.payments(limit = 200)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.items)
        is ApiResult.Failure -> r
    }
    override fun matches(item: Payment, query: String) =
        item.id.startsWith(query) || item.orderId.startsWith(query) || item.transactionId?.lowercase()?.contains(query) == true

    /** Solo el propietario puede ver la cuenta. */
    fun loadAccount() = scope.launch {
        // Con varias pasarelas se configuran en Integraciones: la cuenta de Nuvei propia de la tienda no se usa.
        if (api.integrations().getOrNull().orEmpty().isNotEmpty()) return@launch
        api.nuveiAccount().getOrNull()?.let { a -> _account.update { a } }
    }
    fun webhookUrl(a: NuveiAccount): String = api.webhookUrl(a)

    suspend fun confirm(p: Payment, transactionId: String): String? {
        if (transactionId.isBlank()) return "Escribe el id de la transacción que aparece en tu pasarela"
        return write("Pago resuelto", conflict = "Esa transacción es de otro pago o la pasarela todavía no la ha decidido") { api.resolvePayment(p.id, ResolvePayment(transactionId.trim())) }
    }
    suspend fun markNotCharged(p: Payment): String? =
        write("Pago marcado como no cobrado", conflict = "Este pago ya tiene una transacción en la pasarela o se resolvió mientras tanto") { api.resolvePayment(p.id, ResolvePayment()) }

    suspend fun saveAccount(live: Boolean, appCode: String, appKey: String, clientCode: String, clientKey: String, vat: String, enabled: Boolean): String? {
        val percent = vat.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it < 100 } ?: return "El IVA debe ser un porcentaje, por ejemplo 15"
        if (listOf(appCode, clientCode, clientKey).any { it.isBlank() }) return "Completa los códigos y la clave de cliente"
        if (appKey.isBlank() && account.value?.configured != true) return "Escribe la clave de servidor"
        val body = SaveNuveiAccount(if (live) "LIVE" else "TEST", appCode.trim(), appKey.trim().ifEmpty { null }, clientCode.trim(), clientKey.trim(), percent, enabled)
        return write("Cuenta de Nuvei guardada", conflict = "El cobro con Nuvei todavía no está activado en el servidor de StuvCommerce") {
            api.saveNuveiAccount(body).also { r -> r.getOrNull()?.let { a -> _account.update { a } } }
        }
    }
}

/** Módulo Integraciones: la tienda conecta su pasarela de pago con sus propias credenciales. */
class IntegrationsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<GatewayIntegration>(scope) {
    override suspend fun fetch() = api.integrations()
    override fun matches(item: GatewayIntegration, query: String) = item.name.lowercase().contains(query)

    suspend fun save(item: GatewayIntegration, displayName: String, live: Boolean, values: Map<String, String>, enabled: Boolean): String? {
        if (displayName.trim().length < 2) return "Escribe el nombre que verá quien paga"
        val typed = values.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
        item.fields.firstOrNull { it.name !in typed && !(it.hidden && item.configured) }?.let { return "Falta: ${it.label}" }
        return write("${item.name} guardada", conflict = "No se pudo guardar. Inténtalo de nuevo") {
            api.saveIntegration(item.provider, SaveIntegration(displayName.trim(), if (live) "LIVE" else "TEST", typed, enabled))
        }
    }
}

/** Indicadores del resumen calculados de los últimos pedidos (analítica real: pendiente del backend, Documento Maestro §3.15). */
