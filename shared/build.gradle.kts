import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Everything both apps share: screens, ViewModel, settings. Camera and GPU code is per platform.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    android {
        namespace = "io.github.anthonyjo.tintly.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 24
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Compose resources are packaged through the Android resource pipeline.
        androidResources { enable = true }
        // Robolectric runs the Compose UI tests on the JVM.
        withHostTest { isIncludeAndroidResources = true }
        // Compares the OpenGL ES filters with the shared reference on a real GPU.
        withDeviceTest { instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    }
    // iosArm64는 실제 iPhone, iosSimulatorArm64는 Apple Silicon Mac의 시뮬레이터용이다.
    // 결과물은 iOS 라이브러리 형식인 프레임워크로, Android의 AAR과 비슷하다. baseName이 Swift의 import Shared가 된다.
    // isStatic = true면 별도 파일로 남지 않고 앱 실행 파일 안에 합쳐진다.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "io.github.anthonyjo.tintly.shared")
            // Swift reads the filter list and the shader sources directly.
            export(project(":filter-core"))
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":filter-core"))
            api(libs.compose.foundation)
            api(libs.compose.material3)
            implementation(libs.compose.resources)
            api(libs.lifecycle.viewmodel)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            api(libs.androidx.datastore.preferences.core)
            api(libs.koin.core.viewmodel)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.datastore.preferences)
            implementation(libs.koin.android)
            implementation(libs.camera.core)
            implementation(libs.camera.camera2)
            implementation(libs.camera.lifecycle)
        }
        iosMain.dependencies {
            implementation(libs.koin.compose.viewmodel)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.junit)
            implementation(libs.androidx.test.junit)
            implementation(libs.androidx.test.runner)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.androidx.test.junit)
            implementation(libs.robolectric)
            implementation(libs.compose.ui.test.junit4)
        }
    }
}

compose.resources {
    packageOfResClass = "io.github.anthonyjo.tintly.resources"
}
