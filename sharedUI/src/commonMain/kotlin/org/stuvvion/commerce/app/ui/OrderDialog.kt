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
import org.stuvvion.commerce.app.commerce.Shipment
import org.stuvvion.commerce.app.commerce.formatMoney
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
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pedido #${order.id.take(8)}") },
        text = {
            DialogBody {
                Row(verticalAlignment = Alignment.CenterVertically) { Text(order.customerEmail, Modifier.weight(1f)); OrderStatus(order) }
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
                order.cancelReason?.let { Text("Motivo de la cancelación: $it", color = Brand.Danger, fontSize = 13.sp) }
                if (shipment != null) {
                    HorizontalDivider(color = Brand.Border)
                    ShipmentInfo(shipment)
                }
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
        DangerAction("Reembolsar", "¿Reembolsar ${formatMoney(order.totalCents, order.currency)}?", "Se devuelve el importe completo a ${order.customerEmail}. No se puede deshacer.") { model.refund(order, restock) },
        onDone, onDismiss,
    ) { Toggle("Devolver los productos a las existencias", if (restock) "Vuelven a estar a la venta" else "No se suman", restock) { restock = it } }
}
