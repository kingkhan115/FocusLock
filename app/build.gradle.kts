plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.focuslock.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.focuslock.app"
        // 31 (Android 12) floor: the call-state tracking and the modern
        // accessibility key filter that the lockdown relies on.
        minSdk = 31
        targetSdk = 36
        versionCode = 30
        versionName = "1.30"
    }

    buildTypes {
        release {
            // Shipping build: R8 removes every unused Compose/AndroidX class,
            // resource shrinking drops unused drawables/strings. Without this
            // the release APK was ~30 MB of dex; the shipped one is a few MB.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)

    // Pure-logic unit tests (icon rules, sessions): JVM, no device needed.
    testImplementation("junit:junit:4.13.2")
}
