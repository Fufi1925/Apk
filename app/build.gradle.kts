plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.arena.tiktokextra"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.arena.tiktokextra"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    // Xposed API (compileOnly: the host provides it at runtime)
    compileOnly("de.robv.android.xposed:api:82")
    // No runtime AndroidX dependencies needed - we render UI programmatically
    // so the module stays tiny and works inside TikTok's process without conflicts.
}
