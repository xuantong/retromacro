plugins {
    id("com.android.application") version "8.6.0"
    kotlin("android") version "1.9.25"
}

android {
    namespace = "retromacro.app"
    compileSdk = 35
    buildFeatures {
        aidl = true
        buildConfig = true
    }

    defaultConfig {
        applicationId = "retromacro.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 6
        versionName = "0.2.0-m1f"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
