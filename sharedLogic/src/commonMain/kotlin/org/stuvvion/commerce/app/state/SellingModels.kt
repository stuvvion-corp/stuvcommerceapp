package org.stuvvion.commerce.app.state

import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.stuvvion.commerce.app.commerce.CommerceApi
import org.stuvvion.commerce.app.commerce.CreatedStoreKey
import org.stuvvion.commerce.app.commerce.Discount
import org.stuvvion.commerce.app.commerce.DiscountKind
import org.stuvvion.commerce.app.commerce.EmissionPoint
import org.stuvvion.commerce.app.commerce.InvoicingSettings
import org.stuvvion.commerce.app.commerce.MailSettings
import org.stuvvion.commerce.app.commerce.SaveInvoicing
import org.stuvvion.commerce.app.commerce.SaveDiscount
import org.stuvvion.commerce.app.commerce.SaveMailSettings
import org.stuvvion.commerce.app.commerce.SaveShippingRate
import org.stuvvion.commerce.app.commerce.ShippingRate
import org.stuvvion.commerce.app.commerce.StoreKey
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.commerce.moneyText
import org.stuvvion.commerce.app.commerce.parseMoney
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.dayEnd
import org.stuvvion.commerce.app.core.dayStart
import org.stuvvion.commerce.app.core.localTime

private fun String.items(): List<String> = split(',').map { it.trim() }.filter { it.isNotEmpty() }

data class ShippingRateDraft(
    val name: String = "", val currency: String = "USD", val price: String = "", val freeFrom: String = "", val countries: String = "EC", val cities: String = "",
    val minDays: String = "", val maxDays: String = "", val active: Boolean = true, val position: Int = 0,
) {
    inline fun toSave(fail: (String) -> Nothing): SaveShippingRate {
        if (name.isBlank()) fail("El nombre es obligatorio")
        val cents = parseMoney(price) ?: fail("Precio no válido (usa 0 si es gratis)")
        val free = if (freeFrom.isBlank()) null else parseMoney(freeFrom)?.takeIf { it > 0 } ?: fail("Importe para envío gratis no válido")
        if (countryList.any { c -> c.length != 2 || !c.all { it in 'A'..'Z' } }) fail("Escribe los países con su código de dos letras, por ejemplo EC")
        if (cityList.isNotEmpty() && countryList.size != 1) fail("Para elegir ciudades escribe un solo país")
        val from = if (minDays.isBlank()) null else minDays.trim().toIntOrNull()?.takeIf { it in 0..365 } ?: fail("Días de entrega no válidos")
        val to = if (maxDays.isBlank()) null else maxDays.trim().toIntOrNull()?.takeIf { it in 0..365 } ?: fail("Días de entrega no válidos")
        if (to != null && (from == null || to < from)) fail("El máximo de días debe ser igual o mayor que el mínimo")
        return SaveShippingRate(name.trim(), currency.trim().uppercase(), cents, free, countryList, cityList, from, to, active, position)
    }
    val countryList: List<String> get() = countries.items().map { it.uppercase() }
    val cityList: List<String> get() = cities.items()

    companion object {
        fun of(r: ShippingRate) = ShippingRateDraft(
            r.name, r.currency, moneyText(r.priceCents), r.freeFromCents?.let(::moneyText).orEmpty(), r.countries.joinToString(", "), r.cities.joinToString(", ") { it.replaceFirstChar(Char::uppercase) },
            r.minDays?.toString().orEmpty(), r.maxDays?.toString().orEmpty(), r.active, r.position,
        )
    }
}

class ShippingModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<ShippingRate>(scope) {
    override suspend fun fetch() = api.shippingRates()
    override fun matches(item: ShippingRate, query: String) = item.name.lowercase().contains(query) || item.cities.any { it.contains(query) }

    suspend fun save(rate: ShippingRate?, draft: ShippingRateDraft): String? {
        val body = draft.toSave { return it }
        return write("Forma de envío guardada") { if (rate == null) api.createShippingRate(body) else api.saveShippingRate(rate.id, body) }
    }
}

data class DiscountDraft(
    val code: String = "", val kind: DiscountKind = DiscountKind.PERCENT, val value: String = "", val currency: String = "USD", val minimum: String = "", val usageLimit: String = "",
    val oncePerCustomer: Boolean = false, val from: String = "", val until: String = "", val active: Boolean = true,
) {
    inline fun toSave(fail: (String) -> Nothing): SaveDiscount {
        val clean = code.trim().uppercase()
        if (!Regex("^[A-Z0-9_-]{3,40}$").matches(clean)) fail("El código debe tener de 3 a 40 letras, números o guiones")
        val percent = if (kind != DiscountKind.PERCENT) null else value.trim().toIntOrNull()?.takeIf { it in 1..100 } ?: fail("El porcentaje va de 1 a 100, sin decimales")
        val amount = if (kind != DiscountKind.FIXED) null else parseMoney(value)?.takeIf { it > 0 } ?: fail("Importe no válido (usa por ejemplo 5.00)")
        val min = if (minimum.isBlank()) 0 else parseMoney(minimum) ?: fail("Compra mínima no válida")
        val limit = if (usageLimit.isBlank()) null else usageLimit.trim().toIntOrNull()?.takeIf { it > 0 } ?: fail("El límite de usos debe ser 1 o más")
        val starts = if (from.isBlank()) null else dayStart(from.trim()) ?: fail("Escribe las fechas como 2026-12-31")
        val ends = if (until.isBlank()) null else dayEnd(until.trim()) ?: fail("Escribe las fechas como 2026-12-31")
        if (starts != null && ends != null && ends <= starts) fail("La fecha final es anterior a la inicial")
        val money = currency.trim().uppercase().takeIf { kind == DiscountKind.FIXED || min > 0 }
        return SaveDiscount(clean, kind, percent, amount, money, min, limit, oncePerCustomer, starts?.toString(), ends?.toString(), active)
    }

    companion object {
        fun of(d: Discount) = DiscountDraft(
            d.code, d.kind, d.percent?.toString() ?: d.amountCents?.let(::moneyText).orEmpty(), d.currency ?: "USD", d.minSubtotalCents.takeIf { it > 0 }?.let(::moneyText).orEmpty(),
            d.usageLimit?.toString().orEmpty(), d.oncePerCustomer, d.startsAt?.let { localTime(it).take(10) }.orEmpty(),
            // El final es el primer instante del día siguiente.
            d.endsAt?.let { localTime((Instant.parse(it) - 1.milliseconds).toString()).take(10) }.orEmpty(), d.active,
        )
    }
}

fun Discount.valueLabel(): String = when (kind) {
    DiscountKind.PERCENT -> "$percent %"
    DiscountKind.FIXED -> formatMoney(amountCents ?: 0, currency.orEmpty())
    DiscountKind.FREE_SHIPPING -> "Envío gratis"
}

enum class DiscountState { ACTIVE, SCHEDULED, EXPIRED, USED_UP, OFF }

fun Discount.stateAt(now: Instant = Clock.System.now()): DiscountState = when {
    !active -> DiscountState.OFF
    endsAt != null && now >= Instant.parse(endsAt) -> DiscountState.EXPIRED
    usageLimit != null && used >= usageLimit -> DiscountState.USED_UP
    startsAt != null && now < Instant.parse(startsAt) -> DiscountState.SCHEDULED
    else -> DiscountState.ACTIVE
}

class DiscountsModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<Discount>(scope) {
    override suspend fun fetch() = api.discounts()
    override fun matches(item: Discount, query: String) = item.code.lowercase().contains(query)

    suspend fun save(discount: Discount?, draft: DiscountDraft): String? {
        val body = draft.toSave { return it }
        return write("Descuento guardado", conflict = "Ya existe un descuento con ese código") { if (discount == null) api.createDiscount(body) else api.saveDiscount(discount.id, body) }
    }
}

/** Claves públicas con las que un sitio, o StuvGraph, lee el catálogo y vende. */
/** Correos de los pedidos. */
class MailModel(private val api: CommerceApi) {
    private val _state = MutableStateFlow<MailSettings?>(null)
    val state: StateFlow<MailSettings?> = _state.asStateFlow()

    /** Devuelve el error, o null si salió bien. */
    suspend fun load(): String? = keep(api.mailSettings())
    suspend fun save(contactEmail: String, senderName: String, customerEmails: Boolean, merchantEmails: Boolean, cartReminders: Boolean): String? {
        val email = contactEmail.trim()
        if (email.isNotEmpty() && !Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email)) return "El correo de contacto no es válido"
        if (merchantEmails && email.isEmpty()) return "Escribe tu correo para recibir los pedidos nuevos"
        if (senderName.any { it in "<>\"" }) return "El nombre no puede llevar comillas ni los signos < >"
        return keep(api.saveMailSettings(SaveMailSettings(email.ifEmpty { null }, senderName.trim().ifEmpty { null }, customerEmails, merchantEmails, cartReminders)))
    }
    private fun keep(r: ApiResult<MailSettings>): String? = when (r) {
        is ApiResult.Ok -> { _state.update { r.value }; null }
        is ApiResult.Failure -> r.error.userMessage()
    }
}

/** Factura electrónica: ajustes del comercio. */
class InvoicingModel(private val api: CommerceApi) {
    private val _state = MutableStateFlow<InvoicingSettings?>(null)
    val state: StateFlow<InvoicingSettings?> = _state.asStateFlow()
    private val _points = MutableStateFlow<List<EmissionPoint>>(emptyList())
    val points: StateFlow<List<EmissionPoint>> = _points.asStateFlow()

    /** Devuelve el error, o null si salió bien. Los puntos de emisión solo los puede pedir el propietario. */
    suspend fun load(owner: Boolean): String? {
        val error = keep(api.invoicing())
        if (error != null || !owner || _state.value?.available != true) return error
        return when (val r = api.emissionPoints()) {
            is ApiResult.Ok -> { _points.update { r.value }; null }
            is ApiResult.Failure -> r.error.userMessage()
        }
    }
    suspend fun save(enabled: Boolean, emissionPointId: String?, vatPercent: Int): String? {
        if (enabled && emissionPointId == null) return "Elige el punto de emisión"
        return keep(api.saveInvoicing(SaveInvoicing(enabled, emissionPointId, vatPercent)))
    }
    private fun keep(r: ApiResult<InvoicingSettings>): String? = when (r) {
        is ApiResult.Ok -> { _state.update { r.value }; null }
        is ApiResult.Failure -> r.error.userMessage()
    }
}

class StoreKeysModel(private val api: CommerceApi, scope: CoroutineScope) : ListModel<StoreKey>(scope) {
    override suspend fun fetch(): ApiResult<List<StoreKey>> = when (val r = api.storeKeys()) {
        is ApiResult.Ok -> ApiResult.Ok(r.value.filter { it.revokedAt == null })
        is ApiResult.Failure -> r
    }
    override fun matches(item: StoreKey, query: String) = item.label.lowercase().contains(query)

    /** La clave completa solo existe en esta respuesta. */
    suspend fun create(label: String, storeId: String?, onCreated: (CreatedStoreKey) -> Unit): String? {
        if (label.isBlank()) return "Escribe para qué es la clave"
        return write("Clave creada") { api.createStoreKey(label.trim(), storeId).also { r -> r.getOrNull()?.let(onCreated) } }
    }
    suspend fun revoke(key: StoreKey): String? = write("Clave anulada") { api.revokeStoreKey(key.id) }
}
