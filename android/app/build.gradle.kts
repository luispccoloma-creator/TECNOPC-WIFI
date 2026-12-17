plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val verName = (project.findProperty("verName") as String?) ?: "1.0.0"
val verCode = ((project.findProperty("verCode") as String?) ?: "1").toInt()

android {
    namespace = "com.tecnopc.wifi"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tecnopc.wifi"
        minSdk = 24
        targetSdk = 34
        versionCode = verCode
        versionName = verName
    }

    signingConfigs {
        create("fixed") {
            val path = System.getenv("KEYSTORE_PATH")
            if (path != null && file(path).exists()) {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            val fixed = signingConfigs.getByName("fixed")
            signingConfig = if (fixed.storeFile != null) fixed else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.zxing:core:3.5.3")
}
