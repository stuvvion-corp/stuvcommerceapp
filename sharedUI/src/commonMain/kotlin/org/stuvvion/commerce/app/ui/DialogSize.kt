package org.stuvvion.commerce.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Diálogos anchos del estándar STUVVION: AlertDialog de Material se queda corto para formularios. */
fun Modifier.wideDialog(): Modifier = widthIn(max = 720.dp).fillMaxWidth(0.94f)

val WideDialogProperties = DialogProperties(usePlatformDefaultWidth = false)
