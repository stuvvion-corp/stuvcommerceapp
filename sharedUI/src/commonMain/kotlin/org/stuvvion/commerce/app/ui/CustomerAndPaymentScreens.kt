package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.stuvvion.commerce.app.commerce.Customer
import org.stuvvion.commerce.app.commerce.Payment
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.CustomersModel
import org.stuvvion.commerce.app.state.PaymentsModel

@Composable
fun CustomersScreen(model: CustomersModel, currency: String, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<Customer?>(null) }
    var trading by remember { mutableStateOf<Customer?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Clientes", "Con cuenta en tu tienda o que compraron como invitados", compact)
        SearchField(st.query, model::search, "Buscar por nombre o correo", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no tienes clientes. Aparecen aquí con su primera compra o al crear una cuenta.", { model.refresh() })
        val items = model.visible(st)
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Cliente", 3f) { c: Customer -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Avatar(c.name); Column { CellText(c.name, bold = true); CellText(c.email, muted = true) } } },
                TableColumn("Teléfono", 1.6f) { CellText(it.phone ?: "—", muted = true) },
                TableColumn("Desde", 1.4f) { CellText(localTime(it.createdAt).take(10), muted = true) },
                TableColumn("Tipo", 1.4f) { AccountPill(it) },
                TableColumn("", 1f) { c -> TextButton(onClick = { opened = c }) { Text("Ver") } },
            ),
            compact, key = { it.id },
        ) { c ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(c.name, 40.dp)
                Column(Modifier.weight(1f)) { CellText(c.name, bold = true); CellText(c.email, muted = true) }
                Column(horizontalAlignment = Alignment.End) { AccountPill(c); TextButton(onClick = { opened = c }) { Text("Ver") } }
            }
        }
    }
    opened?.let { c -> CustomerDialog(model, c, canWrite, { opened = null; trading = c }) { opened = null } }
    trading?.let { c -> TradeDialog(model, c, currency, canWrite) { trading = null } }
}

@Composable
private fun AccountPill(c: Customer) = StatusPill(if (c.hasAccount) "Con cuenta" else "Invitado", if (c.hasAccount) Tone.Accent else Tone.Neutral)

@Composable
fun PaymentsScreen(model: PaymentsModel, canWrite: Boolean, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    val account by model.account.collectAsStateWithLifecycle()
    var resolving by remember { mutableStateOf<Payment?>(null) }
    var configuring by remember { mutableStateOf(false) }
    val attention = st.items.count { it.needsAttention }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Pagos", if (attention == 0) "Todos los pagos están al día" else "$attention necesitan tu atención", compact) {
            if (canWrite && account != null) OutlinedButton(onClick = { configuring = true }) { Text("Cuenta de Nuvei") }
        }
        account?.takeIf { canWrite && !it.configured }?.let {
            Panel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Conecta tu cuenta de Nuvei", fontWeight = FontWeight.SemiBold)
                    Text("Tu tienda la necesita para cobrar con tarjeta de verdad.", color = Brand.Muted)
                    Button(onClick = { configuring = true }) { Text("Conectar") }
                }
            }
        }
        SearchField(st.query, model::search, "Buscar por pedido o transacción", Modifier.fillMaxWidth())
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Todavía no hay pagos.", { model.refresh() })
        // Lo que necesita a una persona, primero.
        val items = model.visible(st).sortedByDescending { it.needsAttention }
        if (items.isNotEmpty()) AdaptiveTable(
            items,
            listOf(
                TableColumn("Pedido", 1.4f) { p: Payment -> CellText("#" + p.orderId.take(8), bold = true) },
                TableColumn("Importe", 1.6f) { CellText(formatMoney(it.amountCents, it.currency), bold = true) },
                TableColumn("Transacción", 1.8f) { CellText(it.transactionId ?: "—", muted = true) },
                TableColumn("Fecha", 1.8f) { CellText(localTime(it.createdAt), muted = true) },
                TableColumn("Estado", 1.6f) { PaymentPill(it) },
                TableColumn("", 1.2f) { p -> if (canWrite && p.unconfirmed) TextButton(onClick = { resolving = p }) { Text("Resolver") } },
            ),
            compact, key = { it.id },
        ) { p ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    CellText(formatMoney(p.amountCents, p.currency), bold = true)
                    CellText("#${p.orderId.take(8)} · ${localTime(p.createdAt)}", muted = true)
                }
                Column(horizontalAlignment = Alignment.End) {
                    PaymentPill(p)
                    if (canWrite && p.unconfirmed) TextButton(onClick = { resolving = p }) { Text("Resolver") }
                }
            }
        }
        if (st.items.any { it.status == "REVIEW" }) Text(
            "Un pago por revisar es dinero que Nuvei cobró y no cuadra con el pedido. Devuélvelo desde tu panel de Nuvei y aquí pasará a Devuelto.", color = Brand.Muted,
        )
    }
    resolving?.let { p -> ResolvePaymentDialog(model, p) { resolving = null } }
    account?.takeIf { configuring }?.let { a -> NuveiDialog(model, a) { configuring = false } }
}

@Composable
private fun PaymentPill(p: Payment) = when {
    p.status == "CAPTURED" -> StatusPill("Cobrado", Tone.Success)
    p.status == "DECLINED" -> StatusPill("Rechazado", Tone.Neutral)
    p.status == "REFUNDED" -> StatusPill("Devuelto", Tone.Neutral)
    p.status == "REVIEW" -> StatusPill("Por revisar", Tone.Danger)
    p.sent -> StatusPill("Sin confirmar", Tone.Danger)
    else -> StatusPill("En proceso", Tone.Accent)
}
