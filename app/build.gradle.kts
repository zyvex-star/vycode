plugins {
    id("com.google.gms.google-services")
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    // Kunci tidak disimpan di repo: dibuat dari GitHub Secrets saat build
    signingConfigs { create("release") { storeFile = file("release.keystore"); storePassword = System.getenv("KEYSTORE_PASSWORD"); keyAlias = "vycode"; keyPassword = System.getenv("KEYSTORE_PASSWORD") } }
    buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    lint { checkReleaseBuilds = false; abortOnError = false }
    namespace = "com.zyvex.vycode"
    compileSdk = 35
    defaultConfig { applicationId = "com.zyvex.vycode.studio"; minSdk = 24; targetSdk = 28; versionCode = 53; versionName = "1.27.0" }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
}
