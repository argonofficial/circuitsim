plugins {
    id("com.android.application"); id("org.jetbrains.kotlin.android")
}
android {
    namespace = "s"
    compileSdk = 35
    defaultConfig {
        applicationId = "s.circuitsim"; minSdk = 24; targetSdk = 34; versionCode = 3; versionName = "0.3"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("com.google.android.material:material:1.12.0")
}
