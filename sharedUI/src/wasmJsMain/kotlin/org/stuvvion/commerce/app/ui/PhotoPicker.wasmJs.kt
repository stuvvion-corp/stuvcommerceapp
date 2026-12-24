@file:OptIn(ExperimentalWasmJsInterop::class)

package org.stuvvion.commerce.app.ui

import androidx.compose.runtime.*
import kotlinx.browser.document
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.w3c.dom.HTMLInputElement
import org.w3c.files.FileReader
import org.w3c.files.get

@Composable
actual fun rememberPhotoPicker(onPicked: (List<ByteArray>) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onPicked)
    return {
        val input = document.createElement("input") as HTMLInputElement
        input.type = "file"
        input.accept = "image/jpeg,image/png,image/webp"
        input.multiple = true
        input.onchange = {
            val files = input.files
            val count = minOf(files?.length ?: 0, MAX_PHOTOS_PER_PICK)
            val read = arrayOfNulls<ByteArray>(count)
            var pending = count
            repeat(count) { i ->
                val reader = FileReader()
                // onloadend llega también si la lectura falla: entonces la foto va vacía y se avisa al subirla.
                reader.onloadend = {
                    read[i] = (reader.result as? ArrayBuffer)?.let { buffer -> Int8Array(buffer).let { view -> ByteArray(view.length) { view[it] } } } ?: ByteArray(0)
                    if (--pending == 0) current(read.filterNotNull())
                }
                files!![i]?.let(reader::readAsArrayBuffer)
            }
        }
        input.click()
    }
}
