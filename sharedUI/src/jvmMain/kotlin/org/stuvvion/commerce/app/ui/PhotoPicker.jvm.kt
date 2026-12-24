package org.stuvvion.commerce.app.ui

import androidx.compose.runtime.*
import java.awt.FileDialog
import java.awt.Frame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPhotoPicker(onPicked: (List<ByteArray>) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onPicked)
    return {
        val extensions = listOf("jpg", "jpeg", "png", "webp")
        val dialog = FileDialog(null as Frame?, "Elegir fotos", FileDialog.LOAD).apply {
            isMultipleMode = true
            setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in extensions } // macOS
            file = extensions.joinToString(";") { "*.$it" } // Windows
            isVisible = true
        }
        val files = dialog.files.take(MAX_PHOTOS_PER_PICK)
        if (files.isNotEmpty()) scope.launch { current(withContext(Dispatchers.IO) { files.map { it.readBytes() } }) }
    }
}
