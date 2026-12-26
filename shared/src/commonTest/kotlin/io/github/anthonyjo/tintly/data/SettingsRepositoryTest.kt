package io.github.anthonyjo.tintly.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.CameraSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.assertEquals
import okio.FileSystem
import okio.SYSTEM
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {

    private val file = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tintly_${Random.nextLong().toULong()}.preferences_pb"

    @AfterTest
    fun deleteFile() = FileSystem.SYSTEM.delete(file)

    private fun TestScope.repository(): DataStoreSettingsRepository {
        val store = PreferenceDataStoreFactory.createWithPath(scope = backgroundScope) { file }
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
}
