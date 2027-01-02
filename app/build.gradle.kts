plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.otherwurld.g9"
    compileSdk = 35
    defaultConfig {
        // The app was first called G9 Companion. This id must not change, or updates would install as a second app.
        applicationId = "com.otherwurld.g9companion"
        minSdk = 31
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "19").toInt()
        versionName = "0.1.$versionCode"
    }
    signingConfigs {
        // One fixed key, so each build installs over the last. It protects nothing: see README.
        create("sideload") {
            storeFile = file("sideload.keystore")
            storePassword = "android"; keyAlias = "g9"; keyPassword = "android"
        }
    }
    buildTypes {
        // Compose only runs smoothly in an optimised build, so that is the one to install.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("sideload")
        }
        debug { signingConfig = signingConfigs.getByName("sideload") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":protocol"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation(kotlin("test-junit"))
}
