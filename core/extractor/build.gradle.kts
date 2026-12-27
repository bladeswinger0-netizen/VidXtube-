plugins {
    id("com.android.library")
}

android {
    namespace = "app.vidxtube.core.extractor"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        minSdk = 26
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:network"))
    implementation(project(":core:sabr"))
    implementation(libs.newpipe)
    implementation(libs.innertubex)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ytdlp.library)
    implementation(libs.okhttp)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
