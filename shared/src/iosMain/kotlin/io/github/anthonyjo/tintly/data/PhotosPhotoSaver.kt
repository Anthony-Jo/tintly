package io.github.anthonyjo.tintly.data

import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorSpace
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.Foundation.NSData
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary

/** Adds photos to the Photos app. It asks for add-only access, at the first photo. */
internal class PhotosPhotoSaver : PhotoSaver {
    override suspend fun save(frame: CapturedFrame): String = withContext(Dispatchers.Default) {
        check(requestAddAccess()) { "No permission to add photos" }
        addPhoto(frame.toJpeg().toNSData())
    }

    private suspend fun requestAddAccess(): Boolean = suspendCancellableCoroutine { continuation ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
            continuation.resume(status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited)
        }
    }

    private suspend fun addPhoto(jpeg: NSData): String = suspendCancellableCoroutine { continuation ->
        var id = ""
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            changeBlock = {
                val request = PHAssetCreationRequest.creationRequestForAsset()
                request.addResourceWithType(PHAssetResourceTypePhoto, data = jpeg, options = null)
                id = request.placeholderForCreatedAsset?.localIdentifier.orEmpty()
            },
            completionHandler = { saved, error ->
                if (saved) {
                    continuation.resume(id)
                } else {
                    continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "Photos refused the photo"))
                }
            },
        )
    }
}

internal fun CapturedFrame.toJpeg(): ByteArray {
    val colorType = when (order) {
        CapturedFrame.PixelOrder.RGBA -> ColorType.RGBA_8888
        CapturedFrame.PixelOrder.BGRA -> ColorType.BGRA_8888
    }
    val info = ImageInfo(width, height, colorType, ColorAlphaType.OPAQUE, ColorSpace.sRGB)
    val image = Image.makeRaster(info, pixels, width * CapturedFrame.BYTES_PER_PIXEL)
    try {
        val data = checkNotNull(image.encodeToData(EncodedImageFormat.JPEG, JPEG_QUALITY)) { "JPEG encoding failed" }
        return data.bytes.also { data.close() }
    } finally {
        image.close()
    }
}

private const val JPEG_QUALITY = 95
