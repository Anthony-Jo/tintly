package io.github.anthonyjo.tintly.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import io.github.anthonyjo.tintly.data.FilterThumbnailSource
import io.github.anthonyjo.tintly.data.LegacySettings
import io.github.anthonyjo.tintly.data.MediaStorePhotoSaver
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SamplePhotoThumbnailSource
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val androidModule = module {
    single<DataStore<Preferences>> {
        val context = androidContext()
        PreferenceDataStoreFactory.create(
            migrations = listOf(LegacySettings.migration(context)),
            // Same file as before the shared module, so an update keeps the user's settings.
            produceFile = { context.preferencesDataStoreFile("tintly_settings") },
        )
    }
    factory<PhotoSaver> { MediaStorePhotoSaver(androidContext()) }
    factory<FilterThumbnailSource> { SamplePhotoThumbnailSource() }
}
