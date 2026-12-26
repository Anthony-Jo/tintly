package io.github.anthonyjo.tintly.ui

import kotlin.math.abs
import kotlin.math.roundToLong

/** "29.94" -> "29.9": one decimal and a dot in every locale (common code has no String.format). */
internal fun oneDecimal(value: Double): String {
    val tenths = (abs(value) * 10).roundToLong()
    val sign = if (value < 0 && tenths != 0L) "-" else ""
    return "$sign${tenths / 10}.${tenths % 10}"
}
