plugins { id("com.android.library") }
android { namespace = "app.vidxtube.core.player"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation(project(":core:model"))
    implementation(libs.media3.exoplayer)
    // The service owns adaptive source construction, so keep the DASH/HLS
    // source modules with the player rather than relying on the app shell.
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
