plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.hospitalar.android"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.hospitalar.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.3.0"
        manifestPlaceholders["appAuthRedirectScheme"] = "hospitalar"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release { isMinifyEnabled = false }
    }
}
dependencies {
    implementation("com.google.ar:core:1.48.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("net.openid:appauth:0.11.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
