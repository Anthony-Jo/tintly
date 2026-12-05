package io.github.anthonyjo.tintly.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

interface PhotoSaver {
    /** Saves [frame] as a JPEG in Pictures/Tintly and returns its content URI or path. */
    suspend fun save(frame: CapturedFrame): String
}

class MediaStorePhotoSaver @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PhotoSaver {

    override suspend fun save(frame: CapturedFrame): String = withContext(Dispatchers.IO) {
        val bitmap = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888)
        try {
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(frame.rgbaTopDown()))
            val name = "Tintly_" + SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date()) + ".jpg"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                saveScoped(bitmap, name)
            } else {
                saveLegacy(bitmap, name)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun saveScoped(bitmap: Bitmap, name: String): String {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, MIME_JPEG)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("MediaStore insert failed")
        try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("No output stream for $uri")
            stream.use { writeJpeg(bitmap, it) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
        return uri.toString()
    }

    /** Android 9 and older: write the file directly (WRITE_EXTERNAL_STORAGE), then let the scanner index it. */
    private fun saveLegacy(bitmap: Bitmap, name: String): String {
        @Suppress("DEPRECATION") // Only reached below API 29, where it is the supported way.
        val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
        val dir = File(pictures, ALBUM).apply { mkdirs() }
        val file = File(dir, name)
        file.outputStream().use { writeJpeg(bitmap, it) }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(MIME_JPEG), null)
        return file.absolutePath
    }

    private fun writeJpeg(bitmap: Bitmap, out: OutputStream) {
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
            throw IOException("JPEG encoding failed")
        }
    }

    private companion object {
        const val ALBUM = "Tintly"
        const val MIME_JPEG = "image/jpeg"
        const val JPEG_QUALITY = 95
    }
}
