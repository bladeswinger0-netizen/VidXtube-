plugins { id("com.android.library"); id("com.google.devtools.ksp") }
android { namespace = "app.vidxtube.core.database"; compileSdk = 37; compileSdkMinor = 1
    defaultConfig { minSdk = 26; testInstrumentationRunner = "android.test.InstrumentationTestRunner" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // Robolectric fetches android-all outside Gradle's repository transport.
            // Use Maven Central's canonical endpoint rather than repo1's redirecting endpoint.
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            it.systemProperty("robolectric.dependency.repo.id", "central")
        }
    }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.sqlcipher.android)
    api(libs.javax.inject)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
