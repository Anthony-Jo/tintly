package io.github.anthonyjo.tintly.di

import io.github.anthonyjo.tintly.data.DataStoreSettingsRepository
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.ui.CameraViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * Bindings both platforms share. The platform module adds `DataStore<Preferences>`, `PhotoSaver`
 * and `FilterThumbnailSource`.
 *
 * 여기의 `get()`이 찾는 구현은 `androidModule`과 `iosModule`에 있다. Koin은 빠진 연결을 컴파일할 때가 아니라
 * 실행할 때 알려 주므로, Android 쪽은 `KoinModulesTest`가 대신 확인한다.
 */
val sharedModule = module {
    single<SettingsRepository> { DataStoreSettingsRepository(get()) }
    viewModelOf(::CameraViewModel)
}
