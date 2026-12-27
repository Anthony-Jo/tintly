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

// Android의 androidModule과 같은 자리다. Context가 필요 없는 대신 Swift가 만든 graphics를 받는다.
internal fun iosModule(graphics: IosGraphics) = module {
    single { graphics }
    single<DataStore<Preferences>> { PreferenceDataStoreFactory.createWithPath { settingsPath().toPath() } }
    factory<FilterThumbnailSource> { MetalThumbnailSource(get()) }
    factory<PhotoSaver> { PhotosPhotoSaver() }
}

// Application Support는 사용자에게 보이지 않는 앱 전용 폴더로 context.filesDir에 해당한다.
// 인자 true는 폴더가 없으면 만들라는 뜻이고, 마지막 null은 오류를 받을 자리를 쓰지 않는다는 뜻이다.
@OptIn(ExperimentalForeignApi::class)
private fun settingsPath(): String {
    val directory = checkNotNull(
        NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)?.path,
    ) { "No Application Support directory" }
    return "$directory/tintly_settings.preferences_pb"
}
