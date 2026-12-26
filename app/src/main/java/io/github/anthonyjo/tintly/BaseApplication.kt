package io.github.anthonyjo.tintly

import android.app.Application
import io.github.anthonyjo.tintly.di.androidModule
import io.github.anthonyjo.tintly.di.sharedModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class BaseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@BaseApplication)
            modules(sharedModule, androidModule)
        }
    }
}
