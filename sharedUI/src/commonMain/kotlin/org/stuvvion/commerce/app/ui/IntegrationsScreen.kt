package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.stuvvion.commerce.app.commerce.GatewayIntegration
import org.stuvvion.commerce.app.state.IntegrationsModel

@Composable
fun IntegrationsScreen(model: IntegrationsModel, compact: Boolean) {
    val st by model.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageHeader("Integraciones", "Conecta tu pasarela de pago. Cobra una a la vez y el dinero llega directamente a tu cuenta.", compact)
        StateMessage(st.loading && st.items.isEmpty(), st.error, st.isEmpty, "Esta tienda todavía no tiene pasarelas para conectar aquí. Si cobras con Nuvei, configúralo en Pagos.", { model.refresh() })
        st.items.forEach { item ->
            Panel(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            when { item.enabled -> "Activa"; item.configured -> "Apagada"; else -> "Sin configurar" },
                            if (item.enabled) Tone.Success else Tone.Neutral,
                        )
                    }
                    Text(item.description, color = Brand.Muted, fontSize = 13.sp)
                    OutlinedButton(onClick = { open = if (open == item.provider) null else item.provider }) {
                        Text(if (open == item.provider) "Cerrar" else "Configurar ${item.name}")
                    }
                    if (open == item.provider) IntegrationForm(model, item)
                }
            }
        }
    }
}

@Composable
private fun IntegrationForm(model: IntegrationsModel, item: GatewayIntegration) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(item.displayName) }
    var live by remember { mutableStateOf(item.environment == "LIVE") }
    var enabled by remember { mutableStateOf(item.enabled || !item.configured) }
    val values = remember { mutableStateMapOf<String, String>().apply { item.fields.forEach { put(it.name, it.value) } } }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    OutlinedTextField(name, { name = it }, label = { Text("Nombre que verá quien paga") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Toggle("Cobros reales", if (live) "Producción: cobra de verdad" else "Pruebas: no cobra", live) { live = it }
    Text("Registra esta dirección de avisos en ${item.name}. Sin ella, los pagos no se confirman:", fontSize = 13.sp)
    SelectionContainer { Text(item.callbackUrl, fontWeight = FontWeight.Medium, fontSize = 13.sp) }
    item.fields.forEach { f ->
        OutlinedTextField(
            values[f.name].orEmpty(), { values[f.name] = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(if (f.hidden && item.configured) "${f.label} (vacío = no cambiar)" else f.label) },
            supportingText = f.hint.takeIf { it.isNotEmpty() }?.let { hint -> { Text(hint) } },
            visualTransformation = if (f.hidden) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = if (f.hidden) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        )
    }
    Toggle("Cobrar con ${item.name}", if (enabled) "La tienda cobra con ella" else "Apagada", enabled) { enabled = it }
    ErrorText(error)
    Button(enabled = !saving, onClick = {
        saving = true
        scope.launch { error = model.save(item, name, live, values.toMap(), enabled); saving = false }
    }) { Text(if (saving) "Guardando…" else "Guardar") }
}
