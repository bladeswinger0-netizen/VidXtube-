plugins { id("com.android.library") }
android { namespace = "app.vidxtube.core.player"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core:model")); implementation(project(":core:network")); implementation(project(":core:extractor")); implementation(project(":core:sabr")); implementation(libs.media3.exoplayer); implementation(libs.media3.session); implementation(libs.media3.datasource.cronet); implementation(libs.media3.database); implementation(libs.cronet); implementation(libs.okhttp); implementation(libs.coroutines.android); testImplementation(libs.junit) }
