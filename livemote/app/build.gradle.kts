plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.couchtv.phone"
    compileSdk = 34
    defaultConfig {
        applicationId = "dev.couchtv.phone"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "2.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with this computer's debug key so it installs without a keystore.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // one live WebSocket per TV (TvLink)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // PathParser: the remote's icons drawn from the same SVG paths as the web remote
    implementation("androidx.core:core:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
