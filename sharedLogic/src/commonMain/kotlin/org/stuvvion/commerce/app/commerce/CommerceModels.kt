package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

/** Espejo de `stuvcommerce/docs/api/openapi.json` (contrato versionado del backend). Importes en unidad menor (centavos). */

@Serializable
data class Store(
    val id: String, val code: String, val name: String, val status: String,
    val defaultCurrency: String, val defaultLocale: String, val timezone: String,
    val createdAt: String, val updatedAt: String,
) { val active: Boolean get() = status == "ACTIVE" }

@Serializable
data class CreateStore(val code: String, val name: String, val defaultCurrency: String, val defaultLocale: String, val timezone: String)

@Serializable
data class UpdateStore(val name: String? = null, val defaultCurrency: String? = null, val defaultLocale: String? = null, val timezone: String? = null, val active: Boolean? = null)

@Serializable
data class Product(val sku: String, val name: String, val priceCents: Long, val currency: String, val active: Boolean)

@Serializable
data class ProductPage(val items: List<Product>, val nextAfter: String? = null)

@Serializable
data class CreateProduct(val sku: String, val name: String, val priceCents: Long, val currency: String)

@Serializable
data class UpdateProduct(val name: String? = null, val priceCents: Long? = null, val active: Boolean? = null)

@Serializable
data class Stock(val sku: String, val onHand: Long, val reserved: Long, val available: Long)

@Serializable
data class SetStock(val onHand: Long)

@Serializable
data class OrderLine(val sku: String, val name: String, val quantity: Int, val unitCents: Long)

@Serializable
data class Order(
    val id: String, val status: String, val customerEmail: String, val currency: String, val totalCents: Long,
    val cancelReason: String? = null, val lines: List<OrderLine>, val createdAt: String,
)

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

/** "12.50" → 1250. null si no es un importe válido con hasta 2 decimales. */
fun parseMoney(text: String): Long? {
    val t = text.trim().replace(",", "")
    if (!Regex("^\\d{1,12}(\\.\\d{1,2})?$").matches(t)) return null
    val (u, m) = t.split('.').let { it[0] to (it.getOrNull(1) ?: "0") }
    return u.toLong() * 100 + m.padEnd(2, '0').toLong()
}
