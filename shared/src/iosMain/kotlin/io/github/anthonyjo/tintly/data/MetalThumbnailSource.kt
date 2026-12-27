package io.github.anthonyjo.tintly.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.github.anthonyjo.tintly.camera.IosGraphics
import io.github.anthonyjo.tintly.filter.Filters
import io.github.anthonyjo.tintly.filter.ThumbnailAtlas
import io.github.anthonyjo.tintly.resources.Res
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.Foundation.NSData
import platform.Foundation.create
import platform.posix.memcpy

// Android의 SamplePhotoThumbnailSource에 해당한다. 그리기는 Swift(AppGraphics.renderSquares)가 하고,
// 돌아온 픽셀을 Compose 이미지로 바꾼다. org.jetbrains.skia는 iOS의 Compose가 그림을 그릴 때 쓰는 Skia 라이브러리로,
// 여기서는 android.graphics.Bitmap의 자리를 대신한다.
/** Renders the sample photo through every filter once, off the main thread. */
internal class MetalThumbnailSource(private val graphics: IosGraphics) : FilterThumbnailSource {
    override suspend fun load(): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val photo = Res.readBytes(SAMPLE_PHOTO_PATH).toNSData()
        val size = ThumbnailAtlas.DEFAULT_SIZE_PX
        val info = ImageInfo(size, size, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        val ids = Filters.all.map { it.id }
        val squares = checkNotNull(graphics.renderSquares(photo, ids, size)) { "Metal is unavailable" }
        ids.zip(squares).associate { (id, pixels) ->
            id to Image.makeRaster(info, pixels.toByteArray(), size * ThumbnailAtlas.BYTES_PER_PIXEL).toComposeImageBitmap()
        }
    }
}

/** The sample photo for Swift: the simulator has no camera, so the preview shows this instead. */
object SamplePhoto {
    /** Reads a bundled file; call off the main thread. */
    fun data(): NSData = runBlocking { Res.readBytes(SAMPLE_PHOTO_PATH).toNSData() }
}

// 아래 두 함수는 Kotlin의 ByteArray와 iOS의 NSData를 서로 복사한다. C 함수에는 메모리 주소를 넘겨야 하는데,
// Kotlin/Native의 배열은 가비지 컬렉터가 관리하므로 usePinned로 블록이 끝날 때까지 자리를 고정하고 주소를 얻는다.
// ExperimentalForeignApi는 이런 C 연동 기능이 아직 실험 단계라서 필요한 표시다.
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
