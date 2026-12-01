plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.amritsanjeev.yt2mp3"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.amritsanjeev.yt2mp3"
        // Android 10: saving to Music through MediaStore needs no storage permission.
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        // arm64 for phones, x86_64 for the emulator. yt-dlp's Python and
        // ffmpeg are native code, so each ABI adds tens of MB.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        // youtubedl-android runs Python and ffmpeg from the extracted
        // native libraries folder, so they must not stay inside the APK.
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)

    testImplementation(libs.junit)
    // Android's built-in org.json is a stub in local unit tests.
    testImplementation(libs.org.json)
}
