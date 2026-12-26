package io.github.anthonyjo.tintly.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class OneDecimalTest {

    @Test
    fun `always one decimal and a dot`() {
        assertEquals("29.9", oneDecimal(29.94))
        assertEquals("30.0", oneDecimal(29.96))
        assertEquals("33.4", oneDecimal(33.4))
        assertEquals("0.0", oneDecimal(0.0))
        assertEquals("120.0", oneDecimal(120.0))
        assertEquals("-1.5", oneDecimal(-1.5))
        assertEquals("0.0", oneDecimal(-0.01))
    }
}
