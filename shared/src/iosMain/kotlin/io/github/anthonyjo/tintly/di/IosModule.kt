package io.github.anthonyjo.tintly.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import io.github.anthonyjo.tintly.camera.IosGraphics
import io.github.anthonyjo.tintly.data.FilterThumbnailSource
import io.github.anthonyjo.tintly.data.MetalThumbnailSource
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.PhotosPhotoSaver
import kotlinx.cinterop.ExperimentalForeignApi
import okio.Path.Companion.toPath
import org.koin.dsl.module
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

internal fun iosModule(graphics: IosGraphics) = module {
    single { graphics }
    single<DataStore<Preferences>> { PreferenceDataStoreFactory.createWithPath { settingsPath().toPath() } }
    factory<FilterThumbnailSource> { MetalThumbnailSource(get()) }
    factory<PhotoSaver> { PhotosPhotoSaver() }
}

@OptIn(ExperimentalForeignApi::class)
private fun settingsPath(): String {
    val directory = checkNotNull(
        NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)?.path,
    ) { "No Application Support directory" }
    return "$directory/tintly_settings.preferences_pb"
}
