plugins {
    id("com.android.application")
    kotlin("android")
}

// Opt in with a private keystore outside the checkout. No secrets are required for CI.
val releaseStore = providers.environmentVariable("RETROMACRO_STORE_FILE").orNull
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
        versionCode = 21
        versionName = "0.3.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    signingConfigs {
        if (!releaseStore.isNullOrBlank()) {
            create("distribution") {
                val store = file(releaseStore).canonicalFile
                require(store.isFile && !store.toPath().startsWith(rootDir.canonicalFile.toPath())) {
                    "RETROMACRO_STORE_FILE must point to a private keystore outside the repository"
                }
                require(!store.readBytes().contentEquals(file("debug.keystore").readBytes())) {
                    "The shared development keystore cannot sign a release"
                }
                storeFile = store
                storePassword = providers.environmentVariable("RETROMACRO_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("RETROMACRO_KEY_ALIAS").getOrElse("retromacro")
                keyPassword = providers.environmentVariable("RETROMACRO_KEY_PASSWORD").orNull ?: storePassword
            }
        }
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.findByName("distribution")
        }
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
