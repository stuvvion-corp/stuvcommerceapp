package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

/** Espejo de `stuvcommerce/docs/api/openapi.json` (contrato versionado del backend). Importes en unidad menor (centavos). */

@Serializable
data class Store(
    val id: String, val code: String, val name: String, val status: String,
    val defaultCurrency: String, val defaultLocale: String, val timezone: String,
    val createdAt: String, val updatedAt: String, val displayRates: Map<String, Double> = emptyMap(),
) { val active: Boolean get() = status == "ACTIVE" }

@Serializable
data class CreateStore(val code: String, val name: String, val defaultCurrency: String, val defaultLocale: String, val timezone: String)

@Serializable
data class UpdateStore(val name: String? = null, val defaultCurrency: String? = null, val defaultLocale: String? = null, val timezone: String? = null, val active: Boolean? = null, val displayRates: Map<String, Double>? = null)

@Serializable
data class OrderLine(val sku: String, val name: String, val quantity: Int, val unitCents: Long)

@Serializable
data class Order(
    val id: String, val status: String, val customerEmail: String, val currency: String,
    val subtotalCents: Long, val discountCents: Long = 0, val discountCode: String? = null, val shippingCents: Long = 0, val shippingMethod: String? = null, val totalCents: Long,
    val cancelReason: String? = null, val lines: List<OrderLine>, val shipment: Shipment? = null, val createdAt: String,
    val giftCardCents: Long = 0,
    /** CASH, CARD_TERMINAL, TRANSFER (mostrador) o ACCOUNT (a crédito); null = pagado en línea. */
    val tender: String? = null,
) {
    /** A quién se le vendió, para listas y títulos. */
    val buyer: String get() = customerEmail.ifBlank { "Venta de mostrador" }
    val paidWith: String? get() = when (tender) { "CASH" -> "Efectivo"; "CARD_TERMINAL" -> "Datáfono"; "TRANSFER" -> "Transferencia"; "ACCOUNT" -> "A crédito"; else -> null }
    /** Pagado y todavía sin enviar. */
    val toShip: Boolean get() = status == "CONFIRMED" && shipment?.status == "CREATED"
}

/** `CREATED`, `SHIPPED`, `DELIVERED` o `CANCELLED`. */
@Serializable
data class Shipment(
    val status: String, val carrier: String? = null, val tracking: String? = null, val trackingUrl: String? = null,
    val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String, val shippedAt: String? = null, val deliveredAt: String? = null,
)

@Serializable
data class UpdateShipment(val delivered: Boolean, val carrier: String? = null, val tracking: String? = null, val trackingUrl: String? = null)

@Serializable
data class Refund(val restock: Boolean)

@Serializable
data class OrderPage(val items: List<Order>, val nextBefore: String? = null)

@Serializable
data class Customer(val id: String, val email: String, val name: String, val phone: String? = null, val hasAccount: Boolean, val createdAt: String)

@Serializable
data class CustomerPage(val items: List<Customer>, val nextBefore: String? = null)

@Serializable
data class CustomerAddress(val id: String, val label: String, val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String, val isDefault: Boolean)

@Serializable
data class CustomerDetail(val customer: Customer, val addresses: List<CustomerAddress>)

@Serializable
data class UpdateCustomer(val name: String? = null, val phone: String? = null)

/** `PENDING` con `sent` = Nuvei no confirmó si cobró. `REVIEW` = cobró algo que no cuadra con el pedido. */
@Serializable
data class Payment(
    val id: String, val checkoutId: String, val orderId: String, val amountCents: Long, val currency: String, val status: String,
    val sent: Boolean, val transactionId: String? = null, val detail: String? = null, val createdAt: String,
) {
    val unconfirmed: Boolean get() = status == "PENDING" && sent
    val needsAttention: Boolean get() = unconfirmed || status == "REVIEW"
}

@Serializable
data class PaymentPage(val items: List<Payment>, val nextBefore: String? = null)

@Serializable
data class ResolvePayment(val transactionId: String? = null)

/** Cuenta de Nuvei del comercio. La clave de servidor nunca vuelve del API. */
@Serializable
data class NuveiAccount(
    val configured: Boolean, val environment: String? = null, val appCode: String? = null, val clientAppCode: String? = null, val clientAppKey: String? = null,
    val vatPercent: Double? = null, val enabled: Boolean = false, val webhookPath: String,
)

@Serializable
data class SaveNuveiAccount(
    val environment: String, val appCode: String, val appKey: String? = null, val clientAppCode: String, val clientAppKey: String, val vatPercent: Double, val enabled: Boolean,
)

/** Formato de importes sin coma flotante: 123456 USD → "USD 1,234.56". */
fun formatMoney(cents: Long, currency: String): String {
    val sign = if (cents < 0) "-" else ""
    val abs = if (cents < 0) -cents else cents
    val units = (abs / 100).toString().reversed().chunked(3).joinToString(",").reversed()
    val minor = (abs % 100).toString().padStart(2, '0')
    return "$currency $sign$units.$minor"
}

/** 1250 → "12.50", para editarlo. */
fun moneyText(cents: Long): String = "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"

/** "12.50" o "12,50" → 1250. También con miles: "1,234.50" y "1.234,50". null si no es un importe válido con hasta 2 decimales. */
fun parseMoney(text: String): Long? {
    val t = text.trim()
    val decimals = Regex("[.,](\\d{1,2})$").find(t)
    val units = if (decimals == null) t else t.take(decimals.range.first)
    val thousands = if (decimals?.value?.first() == ',') '.' else ','
    if (!Regex("\\d{1,12}|\\d{1,3}([$thousands]\\d{3}){1,3}").matches(units)) return null
    return units.replace("$thousands", "").toLong() * 100 + (decimals?.groupValues?.get(1) ?: "0").padEnd(2, '0').toLong()
}

/** Ventas = pedidos confirmados; los reembolsados van aparte. */
@Serializable data class DaySales(val date: String, val orders: Long, val salesCents: Long)
@Serializable data class ProductSales(val sku: String, val name: String, val quantity: Long, val amountCents: Long)
@Serializable data class CurrencySales(
    val currency: String, val orders: Long, val salesCents: Long, val refundedOrders: Long, val refundedCents: Long, val byDay: List<DaySales>, val topProducts: List<ProductSales>,
)
@Serializable data class SalesReport(val from: String, val to: String, val zone: String, val currencies: List<CurrencySales>)

/** [hidden]: se escribe oculto y el servidor no lo devuelve; vacío al guardar conserva el guardado. */
@Serializable
data class IntegrationField(val name: String, val label: String, val hidden: Boolean, val hint: String = "", val value: String = "")

/** Una pasarela de pago que la tienda puede conectar. [callbackUrl] es la dirección de avisos que se registra en la pasarela. */
@Serializable
data class GatewayIntegration(
    val provider: String, val name: String, val description: String, val configured: Boolean, val enabled: Boolean, val displayName: String,
    val environment: String, val callbackUrl: String, val fields: List<IntegrationField>,
)

@Serializable
data class SaveIntegration(val displayName: String, val environment: String, val values: Map<String, String>, val enabled: Boolean)
