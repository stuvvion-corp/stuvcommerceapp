package org.stuvvion.commerce.app.ui

import androidx.compose.runtime.Composable

const val MAX_PHOTO_BYTES = 5 * 1024 * 1024
/** En el teléfono las fotos se reducen a este lado mayor y se guardan como JPEG antes de subirlas. */
const val MAX_PHOTO_SIDE = 2048
const val MAX_PHOTOS_PER_PICK = 10

/** Selector de fotos del sistema. Al cancelar no se llama a [onPicked]. La función devuelta abre el selector. */
@Composable
expect fun rememberPhotoPicker(onPicked: (List<ByteArray>) -> Unit): () -> Unit
