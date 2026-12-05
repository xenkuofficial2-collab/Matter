plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ryn.keyflaw"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.ryn.keyflaw"
        minSdk = 26
        targetSdk = 36
        versionCode = 42
        versionName = "1.6.0"
    }
}

// Recovery scaffold only. The original plugin/dependency versions and signing
// configuration are not established by the APK. Do not treat this as a
// reproducible original build until dependencies and source are recovered.
