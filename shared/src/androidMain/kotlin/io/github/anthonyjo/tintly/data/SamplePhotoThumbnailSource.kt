package io.github.anthonyjo.tintly.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.anthonyjo.tintly.camera.SampleThumbnailRenderer
import io.github.anthonyjo.tintly.resources.Res
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Renders the sample photo through every filter once, off the main thread. */
class SamplePhotoThumbnailSource : FilterThumbnailSource {
    override suspend fun load(): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val bytes = Res.readBytes(SAMPLE_PHOTO_PATH)
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val photo = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
            "sample photo could not be decoded"
        }
        try {
            SampleThumbnailRenderer().render(photo).mapValues { (_, bitmap) -> bitmap.asImageBitmap() }
        } finally {
            photo.recycle()
        }
    }
}
