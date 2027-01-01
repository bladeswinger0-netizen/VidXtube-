plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}
chaquopy {
    defaultConfig {
        // Python 3.11 retains arm64 and x86_64 runtime support for phones and CI tooling.
        version = "3.11"
        pip {
            // Avoid RapidFuzz's unavailable Android wheel; a pure-Python shim is bundled.
            // Install all required pure-Python dependencies explicitly without transitive deps.
            options("--no-deps")
            install("requests==2.32.5")
            install("beautifulsoup4==4.15.0")
            install("indic-transliteration==2.3.117")
            install("syncedlyrics==1.0.1")
        }
    }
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
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        targetSdk = 36
        versionCode = 10
        versionName = "3.0.0-infinity-dev"
        val lyricsApiBaseUrl = providers.gradleProperty("swarlyxLyricsApiBaseUrl").orNull
            ?: System.getenv("SWARLYX_LYRICS_API_BASE_URL").orEmpty()
        buildConfigField("String", "SWARLYX_LYRICS_API_BASE_URL", "\"$lyricsApiBaseUrl\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.newpipe)
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:extractor"))
    implementation(project(":core:player"))
    implementation(project(":core:database"))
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
    implementation(libs.lifecycle.viewmodel.compose)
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
