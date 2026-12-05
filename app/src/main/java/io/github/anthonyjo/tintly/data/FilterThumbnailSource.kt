package io.github.anthonyjo.tintly.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anthonyjo.tintly.R
import io.github.anthonyjo.tintly.camera.SampleThumbnailRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** The filter-button pictures: one image per filter id. */
fun interface FilterThumbnailSource {
    suspend fun load(): Map<String, ImageBitmap>
}

/**
 * Renders the bundled sample photo (R.drawable.filter_sample_photo, a 256 px square) through every
 * filter once, off the main thread.
 */
class SamplePhotoThumbnailSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : FilterThumbnailSource {
    override suspend fun load(): Map<String, ImageBitmap> = withContext(Dispatchers.Default) {
        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val photo = checkNotNull(BitmapFactory.decodeResource(context.resources, R.drawable.filter_sample_photo, options)) {
            "sample photo could not be decoded"
        }
        try {
            SampleThumbnailRenderer().render(photo).mapValues { (_, bitmap) -> bitmap.asImageBitmap() }
        } finally {
            photo.recycle()
        }
    }
}
