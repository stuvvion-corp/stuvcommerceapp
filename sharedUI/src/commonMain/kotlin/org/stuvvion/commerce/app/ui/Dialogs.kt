package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.Customer
import org.stuvvion.commerce.app.commerce.CustomerDetail
import org.stuvvion.commerce.app.commerce.NuveiAccount
import org.stuvvion.commerce.app.commerce.Order
import org.stuvvion.commerce.app.commerce.Payment
import org.stuvvion.commerce.app.commerce.Product
import org.stuvvion.commerce.app.commerce.formatMoney
import org.stuvvion.commerce.app.core.ApiResult
import org.stuvvion.commerce.app.core.localTime
import org.stuvvion.commerce.app.state.CustomersModel
import org.stuvvion.commerce.app.state.PaymentsModel
import org.stuvvion.commerce.app.state.ProductsModel

@Composable
private fun DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
private fun ErrorText(message: String?) { message?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) } }

@Composable
fun OrderDialog(order: Order, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Pedido #${order.id.take(8)}") },
    text = {
        DialogBody {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(order.customerEmail, Modifier.weight(1f)); OrderStatus(order.status) }
            Text(localTime(order.createdAt), color = Brand.Muted, fontSize = 13.sp)
            HorizontalDivider(color = Brand.Border)
            order.lines.forEach { l ->
                Row {
                    Column(Modifier.weight(1f)) { Text(l.name); Text("${l.quantity} × ${formatMoney(l.unitCents, order.currency)}", color = Brand.Muted, fontSize = 13.sp) }
                    Text(formatMoney(l.unitCents * l.quantity, order.currency))
                }
            }
            HorizontalDivider(color = Brand.Border)
            Row { Text("Total", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text(formatMoney(order.totalCents, order.currency), fontWeight = FontWeight.SemiBold) }
            order.cancelReason?.let { Text("Motivo de la cancelación: $it", color = Brand.Danger, fontSize = 13.sp) }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
)

@Composable
fun StockDialog(model: ProductsModel, product: Product, onDismiss: () -> Unit) {
    var units by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf("Consultando existencias…") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(product.sku) {
        when (val r = model.stock(product)) {
            is ApiResult.Ok -> { units = r.value.onHand.toString(); info = "${r.value.available} disponibles · ${r.value.reserved} reservadas en compras en curso" }
            is ApiResult.Failure -> { info = ""; error = r.error.userMessage() }
        }
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Existencias de ${product.name}") },
        text = {
            DialogBody {
                Text(info, color = Brand.Muted, fontSize = 13.sp)
                units?.let { v ->
                    OutlinedTextField(v, { units = it }, label = { Text("Unidades en total") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                ErrorText(error)
            }
        },
        confirmButton = {
            Button(enabled = !saving && units != null, onClick = {
                saving = true
                scope.launch { error = model.setStock(product, units.orEmpty()); saving = false; if (error == null) onDismiss() }
            }) { Text(if (saving) "Guardando…" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancelar") } },
    )
}

@Composable
fun CustomerDialog(model: CustomersModel, customer: Customer, canWrite: Boolean, onDismiss: () -> Unit) {
    var detail by remember { mutableStateOf<CustomerDetail?>(null) }
    var orders by remember { mutableStateOf<List<Order>>(emptyList()) }
    var name by remember { mutableStateOf(customer.name) }
    var phone by remember { mutableStateOf(customer.phone.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var erasing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(customer.id) {
        when (val r = model.detail(customer)) { is ApiResult.Ok -> detail = r.value; is ApiResult.Failure -> error = r.error.userMessage() }
        when (val r = model.orders(customer)) { is ApiResult.Ok -> orders = r.value; is ApiResult.Failure -> error = r.error.userMessage() }
    }
    fun run(op: suspend () -> String?) { busy = true; scope.launch { error = op(); busy = false; if (error == null) onDismiss() } }

    if (erasing) AlertDialog(
        onDismissRequest = { if (!busy) erasing = false },
        title = { Text("¿Borrar los datos de este cliente?") },
        text = { DialogBody { Text("Se borran su nombre, teléfono, direcciones y acceso. No se puede deshacer. Sus pedidos se conservan."); ErrorText(error) } },
        confirmButton = { Button(enabled = !busy, onClick = { run { model.erase(customer) } }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Danger)) { Text(if (busy) "Borrando…" else "Borrar datos") } },
        dismissButton = { TextButton(onClick = { erasing = false }, enabled = !busy) { Text("Cancelar") } },
    ) else AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(customer.email) },
        text = {
            DialogBody {
                Text(if (customer.hasAccount) "Tiene cuenta en la tienda" else "Compró como invitado", color = Brand.Muted, fontSize = 13.sp)
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, enabled = canWrite, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Teléfono") }, singleLine = true, enabled = canWrite, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                detail?.addresses?.takeIf { it.isNotEmpty() }?.let { list ->
                    Text("Direcciones", fontWeight = FontWeight.SemiBold)
                    list.forEach { a -> Text("${a.label}: ${a.line1}, ${a.city} ${a.postalCode}, ${a.country}", fontSize = 13.sp) }
                }
                Text("Pedidos con este correo", fontWeight = FontWeight.SemiBold)
                if (orders.isEmpty()) Text("Ninguno", color = Brand.Muted, fontSize = 13.sp)
                orders.forEach { o ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("#${o.id.take(8)} · ${formatMoney(o.totalCents, o.currency)}", Modifier.weight(1f), fontSize = 13.sp); OrderStatus(o.status)
                    }
                }
                if (canWrite) TextButton(onClick = { error = null; erasing = true }, enabled = !busy) { Text("Borrar datos personales", color = Brand.Danger) }
                ErrorText(error)
            }
        },
        confirmButton = { if (canWrite) Button(enabled = !busy, onClick = { run { model.update(customer, name, phone) } }) { Text(if (busy) "Guardando…" else "Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cerrar") } },
    )
}

/** Nuvei no confirmó el cobro: la persona lo comprueba en el panel de Nuvei. El resultado con id lo verifica el servidor, no esta pantalla. */
@Composable
fun ResolvePaymentDialog(model: PaymentsModel, payment: Payment, onDismiss: () -> Unit) {
    var transaction by remember { mutableStateOf(payment.transactionId.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun run(op: suspend () -> String?) { busy = true; scope.launch { error = op(); busy = false; if (error == null) onDismiss() } }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Pago de ${formatMoney(payment.amountCents, payment.currency)} sin confirmar") },
        text = {
            DialogBody {
                Text("Busca en tu panel de Nuvei esta referencia:")
                SelectionContainer { Text(payment.id, fontWeight = FontWeight.Medium, fontSize = 13.sp) }
                Text("Si aparece, copia el id de la transacción y lo comprobamos con Nuvei.")
                OutlinedTextField(transaction, { transaction = it }, label = { Text("Id de la transacción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (payment.transactionId == null) {
                    Text("Si no aparece, no se cobró: el pedido se cancela y el comprador puede volver a pagar.")
                    OutlinedButton(enabled = !busy, onClick = { run { model.markNotCharged(payment) } }) { Text("No aparece en Nuvei") }
                }
                ErrorText(error)
            }
        },
        confirmButton = { Button(enabled = !busy, onClick = { run { model.confirm(payment, transaction) } }) { Text(if (busy) "Comprobando…" else "Comprobar") } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cerrar") } },
    )
}

@Composable
fun NuveiDialog(model: PaymentsModel, account: NuveiAccount, onDismiss: () -> Unit) {
    var live by remember { mutableStateOf(account.environment == "LIVE") }
    var enabled by remember { mutableStateOf(account.enabled || !account.configured) }
    var appCode by remember { mutableStateOf(account.appCode.orEmpty()) }
    var appKey by remember { mutableStateOf("") }
    var clientCode by remember { mutableStateOf(account.clientAppCode.orEmpty()) }
    var clientKey by remember { mutableStateOf(account.clientAppKey.orEmpty()) }
    var vat by remember { mutableStateOf(account.vatPercent?.toString()?.removeSuffix(".0") ?: "15") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Cuenta de Nuvei") },
        text = {
            DialogBody {
                Text("El dinero de tus ventas va directo a tu cuenta de Nuvei.", color = Brand.Muted, fontSize = 13.sp)
                Toggle("Cobros reales", if (live) "Producción: cobra de verdad" else "Pruebas: no cobra", live) { live = it }
                Text("Credenciales de servidor (SERVER)", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(appCode, { appCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(appKey, { appKey = it }, label = { Text(if (account.configured) "Clave (vacía = no cambiarla)" else "Clave") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                Text("Credenciales de cliente (CLIENT)", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(clientCode, { clientCode = it }, label = { Text("Código") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(clientKey, { clientKey = it }, label = { Text("Clave") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(vat, { vat = it }, label = { Text("IVA incluido en tus precios (%)") }, singleLine = true, modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Toggle("Aceptar pagos", if (enabled) "La tienda puede cobrar" else "La tienda no acepta compras", enabled) { enabled = it }
                Text("Pide a Nuvei que envíe los avisos de pago a:", fontSize = 13.sp)
                SelectionContainer { Text(model.webhookUrl(account), fontWeight = FontWeight.Medium, fontSize = 13.sp) }
                ErrorText(error)
            }
        },
        confirmButton = {
            Button(enabled = !saving, onClick = {
                saving = true
                scope.launch { error = model.saveAccount(live, appCode, appKey, clientCode, clientKey, vat, enabled); saving = false; if (error == null) onDismiss() }
            }) { Text(if (saving) "Guardando…" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancelar") } },
    )
}

@Composable
private fun Toggle(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(description, color = Brand.Muted, fontSize = 13.sp) }
        Switch(checked, onChange)
    }
