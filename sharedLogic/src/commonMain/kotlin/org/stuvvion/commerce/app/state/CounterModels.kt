package org.stuvvion.commerce.app.state

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.stuvvion.commerce.app.commerce.Billing
import org.stuvvion.commerce.app.commerce.CheckoutView
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.GiftCard
import org.stuvvion.commerce.app.commerce.IssueGiftCard
import org.stuvvion.commerce.app.commerce.PosQuoteRequest
import org.stuvvion.commerce.app.commerce.PosSaleRequest
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.ProductStatus
import org.stuvvion.commerce.app.commerce.Quote
import org.stuvvion.commerce.app.commerce.SaleLine
import org.stuvvion.commerce.app.commerce.Variant
import org.stuvvion.commerce.app.commerce.parseMoney
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.dayEnd

class GiftCardsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<GiftCard>(scope) {
    override suspend fun fetch() = api.giftCards()
    override fun matches(item: GiftCard, query: String) = item.codeLast4.lowercase().contains(query) || item.note?.lowercase()?.contains(query) == true

    suspend fun issue(amount: String, currency: String, until: String, note: String, onIssued: (String) -> Unit): String? {
        val cents = parseMoney(amount)?.takeIf { it > 0 } ?: return "Importe no válido (usa por ejemplo 25.00)"
        val expires = if (until.isBlank()) null else dayEnd(until.trim())?.toString() ?: return "Escribe la fecha como 2026-12-31"
        return write("Tarjeta emitida") { api.issueGiftCard(IssueGiftCard(cents, currency.trim().uppercase(), expires, note.trim().ifEmpty { null })).also { r -> r.getOrNull()?.code?.let(onIssued) } }
    }
    suspend fun setActive(card: GiftCard, active: Boolean): String? = write(if (active) "Tarjeta activada" else "Tarjeta desactivada") { api.setGiftCardActive(card.id, active) }
}

/** Una línea de la venta en curso. */
data class TicketLine(val sku: String, val name: String, val unitCents: Long, val currency: String, val quantity: Int)

data class Ticket(
    val lines: List<TicketLine> = emptyList(), val email: String = "", val discountCode: String = "", val giftCardCode: String = "",
    val withBilling: Boolean = false, val idType: String = "CEDULA", val idNumber: String = "", val billingName: String = "",
)

/** Venta de mostrador en curso. */
class PosModel(private val api: CommerceApi) {
    private val _ticket = MutableStateFlow(Ticket())
    val ticket: StateFlow<Ticket> = _ticket.asStateFlow()
    private val _quote = MutableStateFlow<Quote?>(null)
    val quote: StateFlow<Quote?> = _quote.asStateFlow()
    /** La misma venta reintentada lleva la misma clave: el servidor no la registra dos veces. */
    private var key: String? = null

    fun edit(change: (Ticket) -> Ticket) { key = null; _ticket.update(change); _quote.value = null }

    fun add(product: Product, variant: Variant) = edit { t ->
        val name = if (variant.title.isBlank()) product.name else "${product.name} · ${variant.title}"
        if (t.lines.any { it.sku == variant.sku }) t.copy(lines = t.lines.map { if (it.sku == variant.sku) it.copy(quantity = it.quantity + 1) else it })
        else t.copy(lines = t.lines + TicketLine(variant.sku, name, variant.priceCents, product.currency, 1))
    }
    fun setQuantity(sku: String, quantity: Int) = edit { t ->
        t.copy(lines = if (quantity < 1) t.lines.filterNot { it.sku == sku } else t.lines.map { if (it.sku == sku) it.copy(quantity = quantity) else it })
    }
    fun clear() = edit { Ticket() }

    suspend fun search(query: String): ApiResult<List<Product>> = when (val r = api.products(query, ProductStatus.ACTIVE, limit = 8)) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.items)
        is ApiResult.Failure -> r
    }

    /** Pide el total al servidor. Devuelve el error, o null. */
    suspend fun price(): String? {
        val t = ticket.value
        if (t.lines.isEmpty()) return null
        return when (val r = api.posQuote(PosQuoteRequest(t.lines.map { SaleLine(it.sku, it.quantity) }, t.email.trim().ifEmpty { null }, t.discountCode.trim().ifEmpty { null }, t.giftCardCode.trim().ifEmpty { null }))) {
            is ApiResult.Ok -> { if (ticket.value == t) _quote.value = r.value; null }
            is ApiResult.Failure -> r.error.userMessage()
        }
    }

    /** Devuelve la venta registrada o el motivo por el que no se pudo. */
    @OptIn(ExperimentalUuidApi::class)
    suspend fun sell(tender: String): Pair<CheckoutView?, String?> {
        val t = ticket.value
        val q = quote.value ?: return null to "Espera a que se calcule el total"
        if (q.discountIssue != null) return null to "Ese código de descuento no se puede usar"
        if (q.giftCardIssue != null) return null to "Esa tarjeta regalo no se puede usar"
        val billing = if (!q.invoiceOffered || !(t.withBilling || q.billingRequired)) null else {
            if (t.idNumber.isBlank() || t.billingName.isBlank()) return null to "Completa la identificación y el nombre para la factura"
            Billing(t.idType, t.idNumber.trim(), t.billingName.trim())
        }
        val attempt = key ?: Uuid.random().toString().also { key = it }
        val body = PosSaleRequest(
            t.lines.map { SaleLine(it.sku, it.quantity) }, tender, q.totalCents, t.email.trim().ifEmpty { null }, billing,
            q.discountCode, t.giftCardCode.trim().ifEmpty { null },
        )
        return when (val r = api.posSale(attempt, body)) {
            is ApiResult.Ok -> { clear(); r.value to null }
            is ApiResult.Failure -> {
                // Sin respuesta no se sabe si quedó registrada: se conserva la clave para repetirla sin duplicar.
                if (r.error.status in 400..499) { key = null; _quote.value = null }
                null to when (r.error.status) {
                    0 -> "Sin conexión. Vuelve a pulsar Cobrar: no se registrará dos veces."
                    409 -> "El precio, las existencias o la tarjeta cambiaron. Revisa el total."
                    422 -> "No se pudo registrar la venta: revisa las existencias."
                    else -> r.error.userMessage()
                }
            }
        }
    }
}

/** "EUR=0.92, COP=4100" → tasas; null si no se entiende. */
fun parseRates(text: String): Map<String, Double>? = text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.associate { part ->
    val pieces = part.split('=')
    val code = pieces[0].trim().uppercase()
    val rate = pieces.getOrNull(1)?.trim()?.toDoubleOrNull()
    if (pieces.size != 2 || code.length != 3 || !code.all { it in 'A'..'Z' } || rate == null || rate <= 0) return null
    code to rate
}
