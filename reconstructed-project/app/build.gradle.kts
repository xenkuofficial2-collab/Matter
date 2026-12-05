plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ryn.keyflaw"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ryn.keyflaw"
        minSdk = 26
        targetSdk = 35
        versionCode = 1 // Verify from the original manifest before producing releases.
        versionName = "1.6.0"
    }
}

// Recovery scaffold only: original dependencies, signing configuration,
// generated sources, and full application source have not been recovered.
