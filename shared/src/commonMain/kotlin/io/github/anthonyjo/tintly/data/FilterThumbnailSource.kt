package io.github.anthonyjo.tintly.data

import androidx.compose.ui.graphics.ImageBitmap

/** The filter-button pictures: one image per filter id. */
fun interface FilterThumbnailSource {
    suspend fun load(): Map<String, ImageBitmap>
}

/** The bundled sample photo behind the buttons, a 256 px square JPEG (Compose resource). */
const val SAMPLE_PHOTO_PATH = "files/filter_sample_photo.jpg"
