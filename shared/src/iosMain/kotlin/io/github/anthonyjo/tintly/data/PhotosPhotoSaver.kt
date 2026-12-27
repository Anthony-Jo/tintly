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

// Android의 MediaStorePhotoSaver에 해당한다. iOS에는 앱이 함께 쓰는 Pictures 폴더가 없고,
// Photos 프레임워크(PH로 시작하는 이름)에 사진을 추가해 달라고 요청한다.
/** Adds photos to the Photos app. It asks for add-only access, at the first photo. */
internal class PhotosPhotoSaver : PhotoSaver {
    override suspend fun save(frame: CapturedFrame): String = withContext(Dispatchers.Default) {
        check(requestAddAccess()) { "No permission to add photos" }
        addPhoto(frame.toJpeg().toNSData())
    }

    // 이미 답한 권한이면 창을 띄우지 않고 바로 결과를 준다. 콜백 방식의 API를 suspend 함수로 감쌌다.
    private suspend fun requestAddAccess(): Boolean = suspendCancellableCoroutine { continuation ->
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
            continuation.resume(status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited)
        }
    }

    // 사진 보관함은 performChanges 안에서만 바꿀 수 있다. 데이터베이스 트랜잭션과 비슷하다.
    // 돌려주는 localIdentifier는 MediaStore의 content URI처럼 저장된 사진을 가리키는 값이다.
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

// Bitmap.compress(JPEG)를 Skia로 하는 것과 같다. Skia 객체는 네이티브 메모리를 쓰므로 bitmap.recycle()처럼
// close()로 바로 돌려준다.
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
