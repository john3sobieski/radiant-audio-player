plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.localplayer"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.localplayer"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Key for cloud download (Dropbox App key). It is not secret (sign-in uses PKCE),
        // but it is not stored in the repository either: it comes from an environment variable (a GitHub Actions variable).
        // If the key is not set, the cloud download block in settings is simply not shown.
        val dropboxKey = (System.getenv("DROPBOX_APP_KEY") ?: "").trim()
        buildConfigField("String", "DROPBOX_APP_KEY", "\"$dropboxKey\"")
        // Scheme of the address Dropbox returns to the app after sign-in (see AndroidManifest.xml)
        manifestPlaceholders["dropboxScheme"] = "db-" + dropboxKey.ifEmpty { "unconfigured" }

        // Native libraries (ONNX Runtime, FFmpeg) go into the APK separately for each architecture. We keep only ARM
        // (all modern and almost all old phones); x86/x86_64 are only needed by emulators and take half of the APK size.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Library translations (Compose, Material, Media3) only for the app's languages; other languages are not needed in the APK:
    // English is used for them anyway.
    androidResources {
        localeFilters += listOf("en", "de", "ru", "uk", "zh", "ja", "fr", "cs", "es", "pl")
    }

    packaging {
        resources {
            // Debug/service files of libraries that play no part in the app's work
            excludes += setOf("DebugProbesKt.bin", "kotlin-tooling-metadata.json")
        }
    }

    // The release signing key is kept outside the repository: the path and password come from environment variables
    // (GitHub Actions secrets). If they are absent (local build, fork), release is signed with the standard
    // Android debug key: such an app installs, but does not update official builds.
    val releaseKeystore = System.getenv("KEYSTORE_PATH")
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "radiant"
                keyPassword = System.getenv("KEY_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8: code shrinking and optimization. Compose runs noticeably smoother in release than in debug.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")

    // ONNX Runtime: runs the Open-Unmix (umxhq) networks for stem separation. Version 1.22+ is needed for 16 KB memory pages (Android 15+).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")

    // Media3 FFmpeg decoder (ALAC). The AAR is built in CI (see .github/workflows/build.yml) and placed in app/libs.
    // If the file is absent (regular local build), the app builds and works without ALAC.
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar"))))
}
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}