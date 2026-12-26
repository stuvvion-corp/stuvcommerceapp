package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
internal fun DialogBody(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)

@Composable
internal fun ErrorText(message: String?) { message?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) } }

@Composable
internal fun Input(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, keyboard: KeyboardType = KeyboardType.Text, help: String? = null, lines: Int = 1) =
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = lines == 1, minLines = lines, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        supportingText = help?.let { { Text(it) } },
    )

/** Campos uno al lado del otro; en móvil, uno debajo de otro. */
@Composable
internal fun FieldRow(compact: Boolean, vararg fields: @Composable (Modifier) -> Unit) =
    if (compact) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { fields.forEach { it(Modifier) } }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { fields.forEach { it(Modifier.weight(1f)) } }

@Composable
internal fun FormSection(title: String, help: String? = null, content: @Composable ColumnScope.() -> Unit) = Panel(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        help?.let { Text(it, color = Brand.Muted, fontSize = 13.sp) }
        content()
    }
}

@Composable
internal fun Toggle(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(description, color = Brand.Muted, fontSize = 13.sp) }
        Switch(checked, onChange)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Choice(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            options.firstOrNull { it.first == selected }?.second.orEmpty().trim(), {}, Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true,
            label = { Text(label) }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
        )
        ExposedDropdownMenu(open, { open = false }) { options.forEach { (value, text) -> DropdownMenuItem({ Text(text) }, onClick = { onSelect(value); open = false }) } }
    }
}

/** Algo que no se puede deshacer: se confirma aparte. [run] devuelve el error, o null si salió bien. */
internal class DangerAction(val label: String, val question: String, val consequence: String, val run: suspend () -> String?)

@Composable
internal fun ConfirmDialog(action: DangerAction, onDone: () -> Unit, onDismiss: () -> Unit, options: @Composable ColumnScope.() -> Unit = {}) {
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(action.question) },
        text = { DialogBody { Text(action.consequence); options(); ErrorText(error) } },
        confirmButton = {
            Button(enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = Brand.Danger), onClick = {
                busy = true
                scope.launch { error = action.run(); busy = false; if (error == null) onDone() }
            }) { Text(if (busy) "Un momento…" else action.label) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } },
    )
}

/** Diálogo que guarda: muestra el error dentro y solo se cierra si salió bien. */
@Composable
internal fun WriteDialog(title: String, onDismiss: () -> Unit, onSubmit: suspend () -> String?, enabled: Boolean = true, danger: DangerAction? = null, content: @Composable ColumnScope.() -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (confirming && danger != null) return ConfirmDialog(danger, onDismiss, { confirming = false })
    AlertDialog(modifier = Modifier.wideDialog(), properties = WideDialogProperties, 
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(title) },
        text = { DialogBody { content(); if (danger != null) TextButton(onClick = { confirming = true }, enabled = !saving) { Text(danger.label, color = Brand.Danger) }; ErrorText(error) } },
        confirmButton = {
            Button(enabled = enabled && !saving, onClick = {
                saving = true
                scope.launch { error = onSubmit(); saving = false; if (error == null) onDismiss() }
            }) { Text(if (saving) "Guardando…" else "Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancelar") } },
    )
}
