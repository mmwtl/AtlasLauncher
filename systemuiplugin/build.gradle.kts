plugins {
    id("com.android.application")
}

android {
    namespace = "com.ecarx.systemui.plugin"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ecarx.systemui.plugin"
        minSdk = 26
        targetSdk = 35
        versionCode = 786
        versionName = "1.0-atlas"
    }

    buildTypes {
        release {
            // Keep reflection entry points intact without extra ProGuard complexity; sign with debug key
            // so the bind-mounted plugin APK is always valid ZIP-signed without requiring release secrets.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
