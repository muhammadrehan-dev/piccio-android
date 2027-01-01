plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.piccio.app"
    compileSdk = 37
    ndkVersion = "30.0.16248370"

    defaultConfig {
        applicationId = "com.piccio.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 2
        versionName = "0.9.13.1-beta"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // Strip unused x86/x86_64 emulator native libs (~50% smaller APK & 2x faster installs)
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        // App uses pure Jetpack Compose ComponentActivity (no FragmentActivity); silence transitive fragment lint check
        disable += "InvalidFragmentVersionForActivityResult"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
            )
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    // Jetpack Compose + Material 3 (SDK 37.0 compatible BOM)
    val composeBom = platform("androidx.compose:compose-bom:2026.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // AndroidX Core, Lifecycle, Instant SplashScreen
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-process:2.9.0")

    // Coroutines & Zero-Reflection JSON Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")

    // Networking (REST + WebSocket)
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // Official Signal Protocol Rust/C++ JNI Library (classical X3DH + Double Ratchet + Sender Keys, zero Java protobuf)
    implementation("org.signal:libsignal-android:0.32.1")

    // Encrypted Local SQLite (SQLCipher with raw 256-bit Keystore hex key for <15ms open)
    implementation("net.zetetic:sqlcipher-android:4.9.0")
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")

    // LiveKit SFU (E2EE SFrame Group Calls) + bundled official org.webrtc.* (1:1 P2P Calls)
    implementation("io.livekit:livekit-android:2.32.0")

    // Fast Encrypted Local Image Rendering
    implementation("io.coil-kt:coil-compose:2.7.0")

    // Native Emoji Keyboard Picker
    implementation("androidx.emoji2:emoji2-emojipicker:1.5.0")

    // Lightweight QR Code Generator (2FA TOTP) & Scanner (Piccio Web QR Login)
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    // Jetpack Media3 ExoPlayer + OkHttp DataSource + HLS/DASH (SimpMusic-style playback)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.5.1")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")

    // Official NewPipeExtractor v0.27.2 (latest YouTube signature & n-param deobfuscation)
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.2")

    // Firebase Cloud Messaging (Data-Only Background Wake-Ups)
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")

    // Unit Tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.signal:libsignal-client:0.32.1")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
