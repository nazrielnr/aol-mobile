import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// The assistant's LLM. Any OpenAI-compatible chat endpoint works (OpenAI, Groq, OpenRouter, Ollama, …).
// Put AI_API_KEY (and optionally AI_BASE_URL, AI_MODEL) in local.properties, which git ignores;
// the app's Settings can override all three on the phone.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun localSetting(name: String, fallback: String): String =
    (localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() } ?: fallback).replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.aol.moneytracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aol.moneytracker"
        minSdk = 26
        targetSdk = 35
        // The release workflow takes both from the tag.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME")?.ifBlank { null } ?: "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "AI_BASE_URL", "\"${localSetting("AI_BASE_URL", "https://api.openai.com/v1")}\"")
        buildConfigField("String", "AI_API_KEY", "\"${localSetting("AI_API_KEY", "")}\"")
        buildConfigField("String", "AI_MODEL", "\"${localSetting("AI_MODEL", "gpt-4o-mini")}\"")
    }

    // The real key only exists in the release workflow; everywhere else the release build uses the debug key.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_FILE")?.ifBlank { null }
    if (releaseKeystore != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("RELEASE_KEY_ALIAS")
            keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            // R8 drops the thousands of unused icons and classes, which is most of what a start had to load.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    // On-device OCR: no per-image API charge and receipt images stay on the phone.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // The receipt scanner's own viewfinder.
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")

    // The shapes Material 3 Expressive's loading indicator morphs between.
    implementation("androidx.graphics:graphics-shapes:1.0.1")

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Indonesian Fintech Logos (idn-finlogos) & Coil SVG Renderer
    implementation("io.github.hafidznoor:idn-finlogos:2.5.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-svg:2.6.0")

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
