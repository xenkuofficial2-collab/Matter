plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    // Keep the original namespace so recovered application classes and R
    // references remain stable. The distinct applicationId allows side-by-side
    // installation without sharing or overwriting the original app's data.
    namespace = "com.ryn.keyflaw"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    defaultConfig {
        applicationId = "com.ryn.keyflaw.matterae"
        minSdk = 26
        targetSdk = 36
        versionCode = 42
        versionName = "1.6.0"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// Recovery scaffold only. The original signing key and complete dependency
// graph are unavailable; this is not yet a functionally equivalent rebuild.
