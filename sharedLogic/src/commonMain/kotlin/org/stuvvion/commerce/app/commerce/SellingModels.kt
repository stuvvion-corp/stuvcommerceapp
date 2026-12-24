package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

@Serializable
data class ShippingRate(
    val id: String, val name: String, val currency: String, val priceCents: Long, val freeFromCents: Long? = null, val countries: List<String> = emptyList(), val cities: List<String> = emptyList(),
    val minDays: Int? = null, val maxDays: Int? = null, val active: Boolean, val position: Int = 0,
)

@Serializable
data class SaveShippingRate(
    val name: String, val currency: String, val priceCents: Long, val freeFromCents: Long? = null, val countries: List<String>, val cities: List<String>,
    val minDays: Int? = null, val maxDays: Int? = null, val active: Boolean, val position: Int = 0,
)

@Serializable
enum class DiscountKind { PERCENT, FIXED, FREE_SHIPPING }

@Serializable
data class Discount(
    val id: String, val code: String, val kind: DiscountKind, val percent: Int? = null, val amountCents: Long? = null, val currency: String? = null, val minSubtotalCents: Long = 0,
    val usageLimit: Int? = null, val oncePerCustomer: Boolean = false, val startsAt: String? = null, val endsAt: String? = null, val active: Boolean, val used: Int = 0,
)

@Serializable
data class SaveDiscount(
    val code: String, val kind: DiscountKind, val percent: Int? = null, val amountCents: Long? = null, val currency: String? = null, val minSubtotalCents: Long,
    val usageLimit: Int? = null, val oncePerCustomer: Boolean, val startsAt: String? = null, val endsAt: String? = null, val active: Boolean,
)

@Serializable
data class StoreKey(val id: String, val label: String, val storeId: String? = null, val createdAt: String, val revokedAt: String? = null)

@Serializable
data class CreateStoreKey(val label: String, val storeId: String? = null)

/** `key` llega una sola vez, al crearla. */
@Serializable
data class CreatedStoreKey(val id: String, val label: String, val key: String)

/** [available] es false si el servidor no tiene proveedor de correo: no se envía nada. */
@Serializable
data class MailSettings(val available: Boolean, val contactEmail: String? = null, val senderName: String? = null, val customerEmails: Boolean = true, val merchantEmails: Boolean = true, val cartReminders: Boolean = false)

@Serializable
data class SaveMailSettings(val contactEmail: String?, val senderName: String?, val customerEmails: Boolean, val merchantEmails: Boolean, val cartReminders: Boolean)

/** Factura electrónica de los pedidos. [available] es false si el servidor no está conectado con Facturación. */
@Serializable
data class InvoicingSettings(val available: Boolean, val enabled: Boolean = false, val emissionPointId: String? = null, val vatPercent: Int = 15)

@Serializable
data class SaveInvoicing(val enabled: Boolean, val emissionPointId: String?, val vatPercent: Int)

@Serializable
data class EmissionPoint(val id: String, val label: String)

/** [status]: PENDING, SENT, AUTHORIZED, REJECTED o CANCELLED. */
@Serializable
data class OrderInvoice(
    val status: String, val accessKey: String? = null, val error: String? = null, val creditNoteNeeded: Boolean = false,
    /** SENT, AUTHORIZED, REJECTED o MANUAL; null si aún no se envió. */
    val creditNoteStatus: String? = null, val creditNoteAccessKey: String? = null, val creditNoteError: String? = null,
)
