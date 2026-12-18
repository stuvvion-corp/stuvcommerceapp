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
