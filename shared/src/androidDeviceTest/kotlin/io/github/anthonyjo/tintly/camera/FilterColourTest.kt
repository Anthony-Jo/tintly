package io.github.anthonyjo.tintly.camera

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.filter.FilterReference
import io.github.anthonyjo.tintly.filter.Filters
import io.github.anthonyjo.tintly.filter.ThumbnailAtlas
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The OpenGL ES output of every filter against the shared CPU reference ([FilterReference]). The
 * iOS app's FilterRendererTests makes the same comparison for Metal, with the same input.
 */
@RunWith(AndroidJUnit4::class)
class FilterColourTest {

    @Test
    fun everyFilterMatchesTheReference() {
        val size = 256
        val input = IntArray(size * size) { i ->
            val x = i % size
            val y = i / size
            Color.rgb(x, y, (x * 7 + y * 3) % 256)
        }
        val photo = Bitmap.createBitmap(input, size, size, Bitmap.Config.ARGB_8888)
        val outputs = SampleThumbnailRenderer(atlas = ThumbnailAtlas(Filters.all.size, size)).render(photo)

        val worst = Filters.all.associate { spec ->
            val output = IntArray(size * size)
            outputs.getValue(spec.id).getPixels(output, 0, size, 0, 0, size, size)
            spec.id to output.indices.maxOf { i ->
                val source = input[i]
                val expected = FilterReference.rgb(
                    spec.id, Color.red(source), Color.green(source), Color.blue(source),
                    u = (i % size + 0.5) / size, v = (i / size + 0.5) / size,
                )
                maxOf(
                    abs(Color.red(expected) - Color.red(output[i])),
                    abs(Color.green(expected) - Color.green(output[i])),
                    abs(Color.blue(expected) - Color.blue(output[i])),
                )
            }
        }
        worst.forEach { (id, difference) -> Log.i("TintlyColour", "filter=$id worst=$difference") }
        // 1 of 255 against the reference on each platform keeps the two apps within 2 of each other.
        assertTrue("$worst", worst.values.all { it <= 1 })
    }
}
