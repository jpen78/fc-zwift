plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "fr.maison.fczwift"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.maison.fczwift"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        getByName("release") {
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
}

dependencies {
    // SDK officiel Garmin pour dialoguer avec une appli Connect IQ de la montre
    implementation("com.garmin.connectiq:ciq-companion-app-sdk:2.4.0@aar")
}
