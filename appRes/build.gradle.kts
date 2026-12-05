plugins {
    alias(libs.plugins.androidLibrary)
}

android {
    namespace = "com.tkolymp.tkolympapp.res"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
}
