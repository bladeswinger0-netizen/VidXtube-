plugins { id("com.android.library") }
android { namespace = "app.vidxtube.core.community"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core:network")); implementation(libs.okhttp); implementation(libs.serialization.json); implementation(libs.coroutines.android); testImplementation(libs.junit) }
