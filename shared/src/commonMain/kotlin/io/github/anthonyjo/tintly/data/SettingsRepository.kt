package io.github.anthonyjo.tintly.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.CameraSettings
import io.github.anthonyjo.tintly.filter.Filters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Last-used filter and camera, restored on the next launch. */
interface SettingsRepository {
    val settings: Flow<CameraSettings>
    suspend fun setFilter(filterId: String)
    suspend fun setFacing(facing: CameraFacing)
}

class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<CameraSettings> = dataStore.data
        // 설정 파일을 읽지 못해도 앱은 기본값으로 켜져야 한다.
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs ->
            CameraSettings(
                filterId = Filters.byIdOrDefault(prefs[KEY_FILTER]).id,
                facing = prefs[KEY_FACING]
                    ?.let { name -> CameraFacing.entries.firstOrNull { it.name == name } }
                    ?: CameraFacing.BACK,
            )
        }

    override suspend fun setFilter(filterId: String) {
        dataStore.edit { it[KEY_FILTER] = filterId }
    }

    override suspend fun setFacing(facing: CameraFacing) {
        dataStore.edit { it[KEY_FACING] = facing.name }
    }

    companion object {
        val KEY_FILTER = stringPreferencesKey("filter_id")
        val KEY_FACING = stringPreferencesKey("camera_facing")
    }
}
