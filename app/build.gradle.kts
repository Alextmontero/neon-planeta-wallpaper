plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.alex.neonplaneta"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.alex.neonplaneta"
        minSdk = 29
        targetSdk = 34
        // every GitHub Actions build gets a higher number, so it installs over the previous one
        val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = build
        versionName = "1.$build"
    }

    signingConfigs {
        // Fixed key kept in the repo: all builds share the same signature, so updates install
        // over the previous version (personal sideloaded app, not for the Play Store).
        create("neon") {
            storeFile = file("neon-release.jks")
            storePassword = "neonplaneta"
            keyAlias = "neon"
            keyPassword = "neonplaneta"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("neon")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
