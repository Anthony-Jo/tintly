package io.github.anthonyjo.tintly.data

import android.content.Context
import androidx.datastore.migrations.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.Filters

/**
 * Stage 1 stored settings in SharedPreferences "tintly_pref": the filter enum name
 * ("POSTERIZE") and the CameraX lens-facing int (0 front, 1 back). This moves them into DataStore
 * once, so an upgrade keeps the user's last filter and camera.
 */
object LegacySettings {
    const val PREFS_NAME = "tintly_pref"
    const val KEY_FILTER = "last_filter"
    const val KEY_CAMERA = "last_camera"

    private const val LENS_FACING_FRONT = 0 // CameraSelector.LENS_FACING_FRONT
    private const val LENS_FACING_BACK = 1 // CameraSelector.LENS_FACING_BACK

    fun filterId(enumName: String?): String? =
        enumName?.lowercase()?.let(Filters::byId)?.id

    fun facing(lensFacing: Int?): CameraFacing? = when (lensFacing) {
        LENS_FACING_FRONT -> CameraFacing.FRONT
        LENS_FACING_BACK -> CameraFacing.BACK
        else -> null
    }

    fun migration(context: Context): SharedPreferencesMigration<Preferences> =
        SharedPreferencesMigration(
            context = context,
            sharedPreferencesName = PREFS_NAME,
            keysToMigrate = setOf(KEY_FILTER, KEY_CAMERA),
        ) { prefs, current ->
            val mutable = current.toMutablePreferences()
            if (current[DataStoreSettingsRepository.KEY_FILTER] == null) {
                filterId(prefs.getString(KEY_FILTER))
                    ?.let { mutable[DataStoreSettingsRepository.KEY_FILTER] = it }
            }
            if (current[DataStoreSettingsRepository.KEY_FACING] == null && prefs.contains(KEY_CAMERA)) {
                facing(prefs.getInt(KEY_CAMERA, LENS_FACING_BACK))
                    ?.let { mutable[DataStoreSettingsRepository.KEY_FACING] = it.name }
            }
            mutable.toPreferences()
        }
}
