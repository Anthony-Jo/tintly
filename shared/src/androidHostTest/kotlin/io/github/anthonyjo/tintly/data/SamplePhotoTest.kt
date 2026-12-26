package io.github.anthonyjo.tintly.data

import android.app.Application
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.resources.Res
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SamplePhotoTest {

    @Test
    fun samplePhotoIsASmall256pxSquare() = runTest {
        val bytes = Res.readBytes(SAMPLE_PHOTO_PATH)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        assertEquals(256, options.outWidth)
        assertEquals(256, options.outHeight)
        assertTrue("kept small: ${bytes.size} bytes", bytes.size < 40_000)
    }
}
