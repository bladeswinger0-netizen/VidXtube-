plugins { id("com.android.library") }
android { namespace = "app.vidxtube.core.model"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

dependencies { testImplementation(libs.junit) }
