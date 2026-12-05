package io.github.anthonyjo.tintly.filter

/**
 * Position math for the endless filter picker: positions run over a huge range and wrap onto
 * [size] filters, so the user can scroll either way forever.
 */
class FilterCarousel(val size: Int) {
    init {
        require(size > 0) { "Carousel needs at least one filter" }
    }

    /** Total item count of the picker. */
    val itemCount: Int = Int.MAX_VALUE

    /** A position in the middle of the range that maps to filter index 0. */
    val startPosition: Int = (Int.MAX_VALUE / 2).let { it - it % size }

    fun indexAt(position: Int): Int = position.mod(size)

    fun initialPosition(filterIndex: Int): Int = startPosition + filterIndex.mod(size)

    /** The position showing [targetIndex] that is fewest steps away from [currentPosition]. */
    fun closestPosition(currentPosition: Int, targetIndex: Int): Int {
        val forward = (targetIndex.mod(size) - indexAt(currentPosition)).mod(size)
        val backward = size - forward
        return if (forward <= backward) currentPosition + forward else currentPosition - backward
    }
}
