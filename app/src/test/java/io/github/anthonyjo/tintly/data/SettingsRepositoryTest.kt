package io.github.anthonyjo.tintly.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.CameraSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.repository(): DataStoreSettingsRepository {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tmp.root.resolve("settings.preferences_pb")
        }
        return DataStoreSettingsRepository(store)
    }

    @Test
    fun `defaults when nothing is stored`() = runTest(UnconfinedTestDispatcher()) {
        assertEquals(CameraSettings(), repository().settings.first())
    }

    @Test
    fun `stores filter and facing`() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.setFilter("vignette")
        repo.setFacing(CameraFacing.FRONT)
        assertEquals(CameraSettings("vignette", CameraFacing.FRONT), repo.settings.first())
    }

    @Test
    fun `unknown stored filter id reads as the default`() = runTest(UnconfinedTestDispatcher()) {
        val repo = repository()
        repo.setFilter("gone")
        assertEquals("none", repo.settings.first().filterId)
    }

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
