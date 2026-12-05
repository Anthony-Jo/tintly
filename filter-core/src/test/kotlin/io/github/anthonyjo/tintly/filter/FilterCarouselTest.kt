package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterCarouselTest {

    private val carousel = FilterCarousel(6)

    @Test
    fun `start position maps to the first filter`() {
        assertEquals(0, carousel.indexAt(carousel.startPosition))
        assertEquals(4, carousel.indexAt(carousel.initialPosition(4)))
    }

    @Test
    fun `positions wrap in both directions`() {
        val start = carousel.startPosition
        assertEquals(5, carousel.indexAt(start - 1))
        assertEquals(0, carousel.indexAt(start + 6))
        assertEquals(1, carousel.indexAt(start - 11))
    }

    @Test
    fun `closest position takes the shorter way`() {
        val start = carousel.startPosition // index 0
        assertEquals(start + 2, carousel.closestPosition(start, 2))
        assertEquals(start - 1, carousel.closestPosition(start, 5))
        assertEquals(start + 3, carousel.closestPosition(start, 3)) // tie goes forward
        assertEquals(start, carousel.closestPosition(start, 0))
    }
}
