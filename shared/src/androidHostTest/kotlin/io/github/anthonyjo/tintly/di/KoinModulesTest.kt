package io.github.anthonyjo.tintly.di

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.data.MediaStorePhotoSaver
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.ui.CameraViewModel
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.robolectric.annotation.Config

/** Hilt checked the graph at compile time; Koin resolves it at run time, so this test does. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class KoinModulesTest {

    @Test
    fun androidGraphResolves() {
        val app = koinApplication {
            androidContext(ApplicationProvider.getApplicationContext())
            modules(sharedModule, androidModule)
        }
        try {
            assertNotNull(app.koin.get<CameraViewModel>())
            assertTrue(app.koin.get<PhotoSaver>() is MediaStorePhotoSaver)
            assertSame(app.koin.get<SettingsRepository>(), app.koin.get<SettingsRepository>())
        } finally {
            app.close()
        }
    }
}
