package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.OrderInvoice
import org.stuvvion.commerce.app.commerce.Shipment
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.OrdersModel

@Composable
fun OrderDialog(model: OrdersModel, order: Order, canWrite: Boolean, onDismiss: () -> Unit) {
    val shipment = order.shipment
    val canShip = canWrite && order.status == "CONFIRMED" && shipment != null && shipment.status != "DELIVERED"
    var carrier by remember { mutableStateOf(shipment?.carrier.orEmpty()) }
    var tracking by remember { mutableStateOf(shipment?.tracking.orEmpty()) }
    var trackingUrl by remember { mutableStateOf(shipment?.trackingUrl.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refunding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun ship(delivered: Boolean) { busy = true; scope.launch { error = model.ship(order, carrier, tracking, trackingUrl, delivered); busy = false; if (error == null) onDismiss() } }

    if (refunding) return RefundDialog(model, order, onDismiss) { refunding = false }
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pedido #${order.id.take(8)}") },
        text = {
            DialogBody {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(order.buyer, Modifier.weight(1f)); OrderStatus(order) }
                Text(localTime(order.createdAt), color = Brand.Muted, fontSize = 13.sp)
                HorizontalDivider(color = Brand.Border)
                order.lines.forEach { l ->
                    Row {
                        Column(Modifier.weight(1f)) { Text(l.name); Text("${l.quantity} × ${formatMoney(l.unitCents, order.currency)}", color = Brand.Muted, fontSize = 13.sp) }
                        Text(formatMoney(l.unitCents * l.quantity, order.currency))
                    }
                }
                HorizontalDivider(color = Brand.Border)
                if (order.totalCents != order.subtotalCents || order.shippingMethod != null) {
                    Amount("Subtotal", order.subtotalCents, order.currency)
                    if (order.discountCents > 0) Amount("Descuento ${order.discountCode.orEmpty()}", -order.discountCents, order.currency)
                    order.shippingMethod?.let { Amount("Envío: $it", order.shippingCents, order.currency) }
                }
                Amount("Total", order.totalCents, order.currency, bold = true)
                if (order.giftCardCents > 0) Amount("Pagado con tarjeta regalo", order.giftCardCents, order.currency)
                order.paidWith?.let { Text("Forma de pago: $it", color = Brand.Muted, fontSize = 13.sp) }
                order.cancelReason?.let { Text("Motivo de la cancelación: $it", color = Brand.Danger, fontSize = 13.sp) }
                if (shipment != null) {
                    HorizontalDivider(color = Brand.Border)
                    ShipmentInfo(shipment)
                }
                InvoiceInfo(model, order, canWrite)
                if (canShip) {
                    Input(carrier, { carrier = it }, "Transportista")
                    Input(tracking, { tracking = it }, "Número de guía")
                    Input(trackingUrl, { trackingUrl = it }, "Enlace de seguimiento")
                    if (shipment.status == "SHIPPED") OutlinedButton(onClick = { ship(true) }, enabled = !busy) { Text("Marcar como entregado") }
                }
                if (canWrite && order.status == "CONFIRMED") TextButton(onClick = { refunding = true }, enabled = !busy) { Text("Reembolsar pedido", color = Brand.Danger) }
                ErrorText(error)
            }
        },
        confirmButton = { if (canShip) Button(onClick = { ship(false) }, enabled = !busy) { Text(if (busy) "Guardando…" else if (shipment.status == "CREATED") "Marcar como enviado" else "Guardar envío") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cerrar") } },
    )
}

@Composable
private fun InvoiceInfo(model: OrdersModel, order: Order, canWrite: Boolean) {
    var invoice by remember(order.id) { mutableStateOf<OrderInvoice?>(null) }
    var error by remember(order.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    fun show(r: ApiResult<OrderInvoice?>) = when (r) {
        is ApiResult.Ok -> { invoice = r.value; error = null }
        is ApiResult.Failure -> error = r.error.userMessage()
    }
    LaunchedEffect(order.id) { show(model.invoice(order)) }
    ErrorText(error)
    val i = invoice ?: return
    HorizontalDivider(color = Brand.Border)
    Text("Factura electrónica", fontWeight = FontWeight.SemiBold)
    Text(
        when (i.status) {
            "AUTHORIZED" -> "Autorizada por el SRI y enviada al comprador"
            "SENT" -> "Enviada, esperando la autorización del SRI"
            "REJECTED" -> "No se pudo emitir"
            "CANCELLED" -> "Anulada antes de emitirse"
            else -> "En cola para emitirse"
        },
        fontSize = 13.sp,
    )
    i.accessKey?.let { SelectionContainer { Text("Clave de acceso: $it", color = Brand.Muted, fontSize = 13.sp) } }
    if (i.status == "REJECTED" || i.status == "PENDING") i.error?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) }
    creditNoteText(i)?.let { (text, problem) -> Text(text, color = if (problem) Brand.Danger else Brand.Muted, fontSize = 13.sp) }
    i.creditNoteAccessKey?.let { SelectionContainer { Text("Clave de la nota de crédito: $it", color = Brand.Muted, fontSize = 13.sp) } }
    val creditRejected = i.creditNoteStatus == "REJECTED"
    if (creditRejected) i.creditNoteError?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) }
    if (canWrite && (i.status == "REJECTED" || creditRejected)) OutlinedButton(onClick = { scope.launch { show(model.retryInvoice(order)) } }) { Text(if (creditRejected) "Reintentar nota de crédito" else "Reintentar factura") }
}

/** Qué decir de la nota de crédito de un pedido reembolsado, y si requiere atención. */
private fun creditNoteText(i: OrderInvoice): Pair<String, Boolean>? = when (i.creditNoteStatus) {
    "AUTHORIZED" -> "Nota de crédito autorizada por el SRI" to false
    "SENT" -> "Nota de crédito enviada: esperando al SRI" to false
    "REJECTED" -> "No se pudo emitir la nota de crédito" to true
    "MANUAL" -> if (i.creditNoteError == "consumer_final") "Factura a consumidor final: el SRI no admite nota de crédito. Revisa la anulación en el portal del SRI." to true
        else "Se reembolsó: emite la nota de crédito en Facturación." to true
    else -> if (i.creditNoteNeeded) "Se reembolsó: la nota de crédito se emitirá automáticamente." to false else null
}

@Composable
private fun Amount(label: String, cents: Long, currency: String, bold: Boolean = false) = Row {
    val weight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    Text(label, Modifier.weight(1f), fontWeight = weight); Text(formatMoney(cents, currency), fontWeight = weight)
}

@Composable
private fun ShipmentInfo(s: Shipment) {
    Text("Enviar a", fontWeight = FontWeight.SemiBold)
    SelectionContainer { Text("${s.recipient}\n${s.line1}\n${s.city} ${s.postalCode}, ${s.country}") }
    s.shippedAt?.let { Text("Enviado el ${localTime(it)}", color = Brand.Muted, fontSize = 13.sp) }
    s.deliveredAt?.let {
        Text("Entregado el ${localTime(it)}", color = Brand.Muted, fontSize = 13.sp)
        listOfNotNull(s.carrier, s.tracking).takeIf { l -> l.isNotEmpty() }?.let { l -> SelectionContainer { Text(l.joinToString(" · "), fontSize = 13.sp) } }
    }
}

@Composable
private fun RefundDialog(model: OrdersModel, order: Order, onDone: () -> Unit, onDismiss: () -> Unit) {
    var restock by remember { mutableStateOf(order.toShip) }
    ConfirmDialog(
        DangerAction("Reembolsar", "¿Reembolsar ${formatMoney(order.totalCents, order.currency)}?", if (order.tender == null) "Se devuelve el importe completo a ${order.buyer}. No se puede deshacer." else "Se anula la venta completa. El dinero cobrado fuera de la pasarela lo devuelves tú; la tarjeta regalo recupera su saldo. No se puede deshacer.") { model.refund(order, restock) },
        onDone, onDismiss,
    ) { Toggle("Devolver los productos a las existencias", if (restock) "Vuelven a estar a la venta" else "No se suman", restock) { restock = it } }
}
