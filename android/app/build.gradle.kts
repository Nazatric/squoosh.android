plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.squoosh.android"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.squoosh.android"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.0.0"
        resourceConfigurations += listOf("en")
    }

    signingConfigs {
        // A committed, throw-away keystore so every CI build is signed with the
        // same key: sideloaded updates install over the previous APK. Not for
        // Play Store distribution (that needs a private upload key).
        create("stable") {
            storeFile = rootProject.file("keystore/squoosh.p12")
            storePassword = "squoosh"
            keyAlias = "squoosh"
            keyPassword = "squoosh"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("stable")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    // JPEG XL ships one ~7 MB native library per ABI. Split the release so a
    // normal phone downloads only its own architecture (~5 MB) instead of a
    // 30 MB universal APK; a universal build is still produced as a fallback.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    packaging {
        jniLibs {
            // Compress the native codec inside the APK: the download is roughly
            // half the size, which matters for sideloading. It is extracted on
            // install, exactly like before Android 6.
            useLegacyPackaging = true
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // JPEG XL: the same codec family squoosh.app ships as WASM (jxl-rs), here as
    // a native .so per ABI. Single dependency, no transitive Compose/network libs.
    // 2.3.0 is the newest release that targets compileSdk 34 (our stack).
    implementation("io.github.awxkee:jxl-coder:2.3.0")
}
