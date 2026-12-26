plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}
android {
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    namespace = "app.vidxtube"
    compileSdk = 37; compileSdkMinor = 1
    defaultConfig {
        applicationId = "app.vidxtube"
        minSdk = 26
        targetSdk = 36
        ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64") }
        versionCode = 10
        versionName = "3.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
chaquopy {
    defaultConfig {
        version = "3.11"
        pip { install("ytmusicapi==1.12.5") }
    }
}
dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:extractor"))
    implementation(project(":core:player"))
    implementation(project(":core:database"))
    implementation(project(":core:intelligence"))
    implementation(project(":core:community"))
    implementation(project(":feature:home"))
    implementation(project(":feature:watch"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.compose)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore)
    implementation(libs.work.runtime)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.okhttp)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
}
