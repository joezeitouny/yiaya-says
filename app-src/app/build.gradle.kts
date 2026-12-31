plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.joe.yiayiasays"

    // Play Asset Delivery: install-time pack holding the ~608 MB of model
    // weights (../models/). The base APK stays small; Play delivers the pack
    // with the app at install time and its files are read through the standard
    // AssetManager — no app code changes, no extra permissions.
    assetPacks += listOf(":models")
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.joe.yiayiasays"
        // minSdk 28: historical floor — the Vulkan backend needed API 28 for its
        // loader entry point before it was removed in v0.14.1. Kept as-is to
        // avoid re-verifying the whole native stack on older APIs.
        minSdk = 28
        targetSdk = 36
        versionCode = 24
        versionName = "0.16.1"

        // arm64-v8a: physical Android phones (Google Pixel and similar).
        // x86_64: lets this same APK also run on the x86_64 test emulator.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // The About screen renders BuildConfig.VERSION_NAME (single source of
        // truth for the version string — it was hardcoded and went stale at
        // 0.3.0). AGP 9 keeps BuildConfig generation opt-in.
        buildConfig = true
    }

    // Phase 2: native whisper.cpp speech-to-text. Compiles the vendored whisper.cpp
    // + ggml (app/src/main/cpp/whisper.cpp) into libyiayia_says_speech.so via CMake/NDK.
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.4.5"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Compose (versions from the BOM). Also brings kotlinx-coroutines transitively.
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.material3)
    implementation(libs.compose.material.icons.extended)

    // Offline EN⇄EL translation (Opus-MT int8 ONNX) + vocab/tokenizer JSON.
    implementation(libs.onnxruntime.android)
    implementation(libs.kotlinx.serialization.json)

    // Tesseract OCR 5.5.0 + Leptonica (arm64-v8a natives; the AAR bundles English
    // traineddata — Greek ell.traineddata is added under assets/tessdata/ and the
    // library extracts both on initialize()). Reads gallery pictures picked via
    // the system photo picker (no CAMERA permission needed since v0.10.0).
    implementation(libs.tesseract.android)
}