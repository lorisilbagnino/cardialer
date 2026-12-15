import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Impostazioni locali (local.properties, non su git): token per gli aggiornamenti e firma.
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.cardialer.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cardialer.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 19
        versionName = "0.10.0"

        // Aggiornamenti in-app dalle release GitHub. Il token (sola lettura, solo questo
        // repository) si mette in local.properties, che non va su git:
        //   cardialer.updateToken=github_pat_…
        val repo = providers.gradleProperty("cardialer.updateRepo").getOrElse("")
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")
        buildConfigField("String", "DONATE_URL", "\"https://ko-fi.com/lorisilbagnino\"")
        buildConfigField("String", "UPDATE_TOKEN", "\"${local.getProperty("cardialer.updateToken", "")}\"")
    }

    // Chiave di CarDialer, usata sia per debug sia per release: così qualunque APK installato
    // in auto si può aggiornare. Senza chiave configurata si usa la firma di debug di Android.
    val carSigning = local.getProperty("cardialer.signing.storeFile")?.let { path ->
        signingConfigs.create("car") {
            storeFile = file(path)
            storePassword = local.getProperty("cardialer.signing.storePassword")
            keyAlias = local.getProperty("cardialer.signing.keyAlias")
            keyPassword = local.getProperty("cardialer.signing.keyPassword")
        }
    }

    buildTypes {
        debug {
            carSigning?.let { signingConfig = it }
        }
        release {
            signingConfig = carSigning ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":core:data"))
    implementation(project(":telephony:api"))
    implementation(project(":telephony:aosp"))
    implementation(project(":telephony:fyt"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.reorderable)
    implementation(libs.glance.appwidget)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.zxing.core)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
