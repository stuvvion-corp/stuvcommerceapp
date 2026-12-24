package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

/** `code` solo llega al emitir la tarjeta. */
@Serializable
data class GiftCard(
    val id: String, val codeLast4: String, val currency: String, val initialCents: Long, val balanceCents: Long, val active: Boolean,
    val expiresAt: String? = null, val note: String? = null, val createdAt: String, val code: String? = null,
)
@Serializable data class IssueGiftCard(val amountCents: Long, val currency: String, val expiresAt: String? = null, val note: String? = null)
@Serializable data class GiftCardStatus(val active: Boolean)

@Serializable data class SaleLine(val sku: String, val quantity: Int)
@Serializable data class PosQuoteRequest(val lines: List<SaleLine>, val customerEmail: String? = null, val discountCode: String? = null, val giftCardCode: String? = null)
/** [tender]: CASH, CARD_TERMINAL o TRANSFER. */
@Serializable data class PosSaleRequest(
    val lines: List<SaleLine>, val tender: String, val expectedTotalCents: Long, val customerEmail: String? = null, val billing: Billing? = null,
    val discountCode: String? = null, val giftCardCode: String? = null,
)
@Serializable data class Billing(val idType: String, val idNumber: String, val name: String)
@Serializable data class Quote(
    val currency: String, val subtotalCents: Long, val discountCents: Long = 0, val discountCode: String? = null, val discountIssue: String? = null, val totalCents: Long,
    val invoiceOffered: Boolean = false, val billingRequired: Boolean = false, val giftCardCents: Long = 0, val giftCardIssue: String? = null, val amountDueCents: Long,
)
@Serializable data class CheckoutView(val id: String, val status: String, val failureReason: String? = null, val orderId: String? = null, val totalCents: Long? = null, val currency: String? = null)

/** Condiciones de un cliente de empresa. [creditDays] 0 = paga al comprar. */
@Serializable data class TradeAccount(val companyName: String, val currency: String, val discountPercent: Int = 0, val creditDays: Int = 0, val creditLimitCents: Long = 0)
@Serializable data class AccountCharge(val ref: String, val amountCents: Long, val currency: String, val dueAt: String, val createdAt: String, val settledAt: String? = null, val releasedAt: String? = null) {
    val owed: Boolean get() = settledAt == null && releasedAt == null
}
@Serializable data class TradeStatement(val account: TradeAccount? = null, val owedCents: Long = 0, val charges: List<AccountCharge> = emptyList())
