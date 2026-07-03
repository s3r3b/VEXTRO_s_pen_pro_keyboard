import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ── Release Signing — load secrets from local keystore.properties ──────────
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) load(keystorePropsFile.inputStream())
}

android {
    namespace = "com.spenprokeyboard"
    compileSdk = 36
    ndkVersion = "35.2.12209324"

    defaultConfig {
        applicationId = "com.spenprokeyboard"
        minSdk = 36           // Android 16 exclusively — no legacy baggage
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ── Native / CMake configuration ──────────────────────────────────────
        externalNativeBuild {
            cmake {
                cppFlags += listOf(
                    "-std=c++20",           // Modern C++ for performance-critical native code
                    "-O3",                  // Full optimization
                    "-ffast-math",          // Relaxed FP for rendering math
                    "-march=armv9-a",       // ARM v9 target (Snapdragon 8 Gen 3+)
                    "-DANDROID_API=36"
                )
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DANDROID_PLATFORM=latest"  // NDK 27 max=35; "latest" uses highest available
                )
            }
        }

        ndk {
            abiFilters += listOf("arm64-v8a") // S Pen devices are always arm64
        }
    }

    signingConfigs {
        create("release") {
            storeFile     = file(keystoreProps["storeFile"] as String)
            storePassword = keystoreProps["storePassword"] as String
            keyAlias      = keystoreProps["keyAlias"]      as String
            keyPassword   = keystoreProps["keyPassword"]   as String
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            signingConfig   = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable    = true
            isJniDebuggable = true // Enable native debugger in debug builds
        }
    }

    // ── External Native Build (CMakeLists.txt) ─────────────────────────────
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xcontext-receivers",       // Enable context receivers for clean API design
            "-opt-in=kotlin.RequiresOptIn"
        )
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Core AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)

    // Jetpack Compose (BOM-managed)
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.material.android)         // Theme.Material3.DynamicColors.DayNight
    implementation(libs.androidx.activity.compose)

    // Lifecycle & SavedState — required for ComposeView hosted in InputMethodService (non-Activity)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.savedstate)

    // Low-Latency Graphics — GLFrontBufferRenderer lives here
    implementation(libs.androidx.graphics.core)

    // AI / ML Engine — Digital Ink Recognition
    implementation(libs.mlkit.digital.ink)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
