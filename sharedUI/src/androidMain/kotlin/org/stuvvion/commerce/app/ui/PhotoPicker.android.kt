package org.stuvvion.commerce.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPhotoPicker(onPicked: (List<ByteArray>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onPicked)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS_PER_PICK)) { uris ->
        // Una foto ilegible va vacía: así se avisa al subirla en vez de perderse en silencio.
        if (uris.isNotEmpty()) scope.launch { current(withContext(Dispatchers.IO) { uris.map { runCatching { context.readPhoto(it) }.getOrNull() ?: ByteArray(0) } }) }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Reduce y convierte a JPEG (también HEIC). Desde Android 9 respeta la orientación de la cámara. */
private fun Context.readPhoto(uri: Uri): ByteArray? {
    val bitmap = if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.width, info.size.height)
            if (side > MAX_PHOTO_SIDE) decoder.setTargetSize(info.size.width * MAX_PHOTO_SIDE / side, info.size.height * MAX_PHOTO_SIDE / side)
        }
    } else {
        // Android 7 y 8: sin orientación EXIF; se envía el archivo tal cual si ya cabe.
        val original = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (original.size <= MAX_PHOTO_BYTES) return original
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(original, 0, original.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_PHOTO_SIDE) sample *= 2
        BitmapFactory.decodeByteArray(original, 0, original.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    }
    return ByteArrayOutputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out); out.toByteArray() }
}
