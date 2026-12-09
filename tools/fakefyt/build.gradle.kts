// Finto servizio FYT (com.syu.ms) per provare CarDialer sull'emulatore come su un'autoradio FYT.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.syu.ms"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.syu.ms"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "fake-1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
