package io.github.anthonyjo.tintly.data

import io.github.anthonyjo.tintly.filter.CameraFacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LegacySettingsTest {

    @Test
    fun `stage 1 SharedPreferences values map to the new ids`() {
        assertEquals("posterize", LegacySettings.filterId("POSTERIZE"))
        assertEquals("grayscale", LegacySettings.filterId("GRAYSCALE"))
        assertNull(LegacySettings.filterId("UNKNOWN"))
        assertNull(LegacySettings.filterId(null))
        assertEquals(CameraFacing.FRONT, LegacySettings.facing(0))
        assertEquals(CameraFacing.BACK, LegacySettings.facing(1))
        assertNull(LegacySettings.facing(7))
    }
}
