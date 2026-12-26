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
import kotlinx.cinterop.allocArrayOf
import kotlinx.cinterop.memScoped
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

/** Renders the sample photo through every filter once, off the main thread. */
internal class MetalThumbnailSource(private val graphics: IosGraphics) : FilterThumbnailSource {
    override suspend fun load(): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val photo = Res.readBytes(SAMPLE_PHOTO_PATH).toNSData()
        val size = ThumbnailAtlas.DEFAULT_SIZE_PX
        val info = ImageInfo(size, size, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)
        Filters.all.associate { spec ->
            val pixels = checkNotNull(graphics.renderSquare(photo, spec.id, size)) { "Metal is unavailable" }
            spec.id to Image.makeRaster(info, pixels.toByteArray(), size * ThumbnailAtlas.BYTES_PER_PIXEL).toComposeImageBitmap()
        }
    }
}

/** The sample photo for Swift: the simulator has no camera, so the preview shows this instead. */
object SamplePhoto {
    /** Reads a bundled file; call off the main thread. */
    fun data(): NSData = runBlocking { Res.readBytes(SAMPLE_PHOTO_PATH).toNSData() }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData = memScoped {
    NSData.create(bytes = allocArrayOf(this@toNSData), length = size.toULong())
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
