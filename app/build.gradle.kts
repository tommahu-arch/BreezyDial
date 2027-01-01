plugins {
    id("com.android.application")
}

android {
    namespace = "dev.tommahu.breezydial"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.tommahu.breezydial"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1"
    }

    // The release key lives outside the project; its path and passwords are in ~/.gradle/gradle.properties.
    signingConfigs {
        create("release") {
            val file = providers.gradleProperty("BREEZYDIAL_STORE_FILE").orNull
            if (file != null) {
                storeFile = file(file)
                storePassword = providers.gradleProperty("BREEZYDIAL_STORE_PASSWORD").get()
                keyAlias = providers.gradleProperty("BREEZYDIAL_KEY_ALIAS").get()
                keyPassword = providers.gradleProperty("BREEZYDIAL_KEY_PASSWORD").get()
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Fallback refresh only (CLAUDE.md). JSON parsing uses the platform's org.json.
    implementation("androidx.work:work-runtime:2.12.0")
}
