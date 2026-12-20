plugins { id("com.android.library"); id("com.google.devtools.ksp") }
android { namespace = "app.vidxtube.core.database"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler) }
