package org.stuvvion.commerce.app.commerce

import kotlinx.serialization.Serializable

@Serializable
data class Attention(val paymentsReady: Boolean, val stuckCheckouts: Long, val unconfirmedPayments: Long, val paymentsInReview: Long) {
    val isEmpty: Boolean get() = paymentsReady && stuckCheckouts + unconfirmedPayments + paymentsInReview == 0L
}

@Serializable
data class CheckoutTotals(val total: Long, val completed: Long, val failed: Long, val underReview: Long, val inProgress: Long) {
    /** Porcentaje de compras completadas entre las que ya terminaron; null si no terminó ninguna. */
    val completionRate: Int? get() = (completed + failed).takeIf { it > 0 }?.let { (completed * 100 / it).toInt() }
}

@Serializable
data class CheckoutDuration(val p50Ms: Long? = null, val p95Ms: Long? = null)

@Serializable
data class CheckoutPoint(val at: String, val total: Long, val completed: Long, val failed: Long)

@Serializable
data class ReasonCount(val reason: String, val count: Long)

@Serializable
data class PaymentTotals(val captured: Long, val declined: Long, val refunded: Long)

@Serializable
data class NoticeHealth(val accepted: Long, val rejected: Long, val retried: Long, val lastAcceptedAt: String? = null)

@Serializable
data class RouteStats(val method: String, val route: String, val requests: Long, val errors: Long, val p95Ms: Long)

@Serializable
data class ApiHealth(val requests: Long, val errors4xx: Long, val errors5xx: Long, val p50Ms: Long, val p95Ms: Long, val routes: List<RouteStats>)

@Serializable
data class ObservabilityOverview(
    val period: String, val from: String, val attention: Attention, val checkouts: CheckoutTotals, val previousCheckouts: CheckoutTotals, val duration: CheckoutDuration,
    val series: List<CheckoutPoint>, val failures: List<ReasonCount>, val payments: PaymentTotals, val declines: List<ReasonCount>, val notices: NoticeHealth, val api: ApiHealth,
)

@Serializable
data class RecordedRequest(
    val id: Long, val requestId: String, val method: String, val route: String, val status: Int, val durationMs: Int,
    val errorCode: String? = null, val userAgent: String? = null, val createdAt: String,
)

@Serializable
data class RequestPage(val items: List<RecordedRequest>, val nextBefore: Long? = null)

/** Motivo de una compra fallida o de un rechazo, en palabras. Lo que escribe el banco se muestra tal cual. */
fun reasonText(reason: String): String {
    val (code, sku) = reason.split(':', limit = 2).let { it[0] to it.getOrNull(1) }
    return when (code) {
        "out_of_stock" -> "Sin existencias"
        "product_unavailable" -> "Producto no disponible"
        "currency_mismatch" -> "La moneda no coincide"
        "missing_payment_token" -> "Faltan los datos de la tarjeta"
        "payment_declined" -> "Pago rechazado"
        "payment_gateway_unavailable" -> "La pasarela no respondió"
        "payment_unconfirmed" -> "Pago sin confirmar"
        "refund_pending" -> "Devolución pendiente"
        "payments_not_configured" -> "Cobro sin configurar"
        "currency_not_supported" -> "Moneda no admitida por Nuvei"
        "nuvei_credentials_rejected" -> "Nuvei no aceptó las credenciales"
        "card_rejected", "declined" -> "Tarjeta rechazada"
        "3ds_challenge_required" -> "El banco pidió verificación adicional"
        "not_charged_confirmed_by_owner" -> "Marcado como no cobrado"
        "unknown" -> "Sin detalle"
        else -> return reason
    } + (sku?.let { " ($it)" } ?: "")
}

/** 850 → "850 ms"; 2340 → "2.3 s". */
fun formatDuration(ms: Long): String = if (ms < 1000) "$ms ms" else (ms / 100).let { "${it / 10}.${it % 10} s" }
