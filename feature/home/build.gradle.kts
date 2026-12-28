plugins { id("com.android.library"); id("org.jetbrains.kotlin.plugin.compose") }
android { namespace = "app.vidxtube.feature.home"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(project(":core:database")); implementation(project(":core:network")); implementation(project(":core:model")); implementation(project(":core:extractor")); implementation(project(":core:community")); implementation(libs.coroutines.android); implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.material3); implementation(libs.compose.icons); implementation(libs.lifecycle.compose) }
