plugins { id("com.android.library") }

android {
    namespace = "app.vidxtube.core.sabr"
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:model"))
    testImplementation(libs.junit)
}
