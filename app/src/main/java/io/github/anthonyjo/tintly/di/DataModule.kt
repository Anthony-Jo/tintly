package io.github.anthonyjo.tintly.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.anthonyjo.tintly.data.DataStoreSettingsRepository
import io.github.anthonyjo.tintly.data.FilterThumbnailSource
import io.github.anthonyjo.tintly.data.LegacySettings
import io.github.anthonyjo.tintly.data.MediaStorePhotoSaver
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SamplePhotoThumbnailSource
import io.github.anthonyjo.tintly.data.SettingsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun bindPhotoSaver(impl: MediaStorePhotoSaver): PhotoSaver

    @Binds
    abstract fun bindFilterThumbnailSource(impl: SamplePhotoThumbnailSource): FilterThumbnailSource

    companion object {
        @Provides
        @Singleton
        fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(
                migrations = listOf(LegacySettings.migration(context)),
                produceFile = { context.preferencesDataStoreFile("tintly_settings") },
            )
    }
}
