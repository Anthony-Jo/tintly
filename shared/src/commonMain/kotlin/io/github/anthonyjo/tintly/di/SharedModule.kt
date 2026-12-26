package io.github.anthonyjo.tintly.di

import io.github.anthonyjo.tintly.data.DataStoreSettingsRepository
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.ui.CameraViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Bindings both platforms share. The platform module adds `DataStore<Preferences>`, `PhotoSaver`
 * and `FilterThumbnailSource`.
 */
val sharedModule = module {
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
    viewModelOf(::CameraViewModel)
}
