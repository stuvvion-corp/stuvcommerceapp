@file:OptIn(ExperimentalForeignApi::class)

package org.stuvvion.commerce.app.ui

import androidx.compose.runtime.*
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

/** Fototeca de iOS (PHPicker): no necesita permiso porque la app solo recibe las fotos elegidas. */
@Composable
actual fun rememberPhotoPicker(onPicked: (List<ByteArray>) -> Unit): () -> Unit {
    val current by rememberUpdatedState(onPicked)
    val delegate = remember { PickerDelegate { current(it) } } // UIKit no retiene el delegado
    return {
        val configuration = PHPickerConfiguration()
        configuration.filter = PHPickerFilter.imagesFilter
        configuration.selectionLimit = MAX_PHOTOS_PER_PICK.toLong()
        val picker = PHPickerViewController(configuration = configuration)
        picker.delegate = delegate
        topController()?.presentViewController(picker, animated = true, completion = null)
    }
}

private class PickerDelegate(private val onPicked: (List<ByteArray>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val results = didFinishPicking.filterIsInstance<PHPickerResult>()
        if (results.isEmpty()) return
        val photos = arrayOfNulls<ByteArray>(results.size)
        var pending = results.size
        results.forEachIndexed { i, result ->
            result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                val jpeg = data?.let(::toJpeg) ?: ByteArray(0) // vacía: se avisa al subirla
                // Los avisos llegan en hilos distintos: se juntan en el principal.
                dispatch_async(dispatch_get_main_queue()) {
                    photos[i] = jpeg
                    if (--pending == 0) onPicked(photos.filterNotNull())
                }
            }
        }
    }
}

/** Reduce y convierte a JPEG (también HEIC), aplicando la orientación de la cámara. */
private fun toJpeg(data: NSData): ByteArray? {
    val image = UIImage.imageWithData(data) ?: return null
    val (width, height) = image.size.useContents { width to height }
    val scale = minOf(1.0, MAX_PHOTO_SIDE / maxOf(width, height))
    val size = CGSizeMake(width * scale, height * scale)
    val format = UIGraphicsImageRendererFormat().apply { this.scale = 1.0; opaque = true }
    val resized = UIGraphicsImageRenderer(size, format).imageWithActions { image.drawInRect(CGRectMake(0.0, 0.0, width * scale, height * scale)) }
    val jpeg = UIImageJPEGRepresentation(resized, 0.85) ?: return null
    return ByteArray(jpeg.length.toInt()).also { out -> if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), jpeg.bytes, jpeg.length) } }
}

/** Pantalla visible más arriba: un diálogo abierto ya ocupa la raíz. */
private fun topController(): UIViewController? {
    val windows = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>().flatMap { it.windows }.filterIsInstance<UIWindow>()
    var top = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController
    while (true) top = top?.presentedViewController ?: return top
}
