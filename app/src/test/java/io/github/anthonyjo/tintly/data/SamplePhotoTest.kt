package io.github.anthonyjo.tintly.data

import android.app.Application
import android.graphics.BitmapFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class SamplePhotoTest {

    @Test
    fun samplePhotoIsASmall256pxSquare() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, R.drawable.filter_sample_photo, options)
        assertEquals(256, options.outWidth)
        assertEquals(256, options.outHeight)
        context.resources.openRawResource(R.drawable.filter_sample_photo).use { stream ->
            val size = stream.readBytes().size
            assertEquals("kept small: $size bytes", true, size < 40_000)
        }
    }
}
