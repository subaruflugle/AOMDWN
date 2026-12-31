plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aomdwn.browser"
    compileSdk = 34

    defaultConfig {
        // -Psideload builds a test package that installs next to the released app instead of over it.
        applicationId = if (project.hasProperty("sideload")) "com.aomdwn.browser.test" else "com.aomdwn.browser"
        minSdk = 24
        targetSdk = 34
        versionCode = 34
        versionName = "2.0.0"
    }

    signingConfigs {
        create("release") {
            // The key that signs the app never sits in the repository: it comes in as a file the build machine makes
            // from a secret, so a public repository cannot hand anyone the key to publish an update in this app's name.
            val store = System.getenv("AOMDWN_STORE_FILE")
            if (!store.isNullOrBlank()) {
                storeFile = file(store)
                storePassword = System.getenv("AOMDWN_STORE_PASSWORD")
                keyAlias = System.getenv("AOMDWN_KEY_ALIAS")
                keyPassword = System.getenv("AOMDWN_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed when the key is there, unsigned otherwise, so a build without the secret still compiles.
            if (!System.getenv("AOMDWN_STORE_FILE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    defaultConfig {
        // x86_64 is only for the emulator build; a phone gets the two ARM ABIs, which keeps the
        // APK about 40 MB smaller than carrying the x86 build of the core as well.
        ndk {
            abiFilters += if (project.hasProperty("emu")) listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            else listOf("arm64-v8a", "armeabi-v7a")
        }
    }
}

dependencies {
    // The tunnel: Xray core (LGPL-3.0) with its own tun inbound. CI downloads the AAR into
    // app/libs, so the repository does not carry 60 MB of binaries.
    implementation(files("libs/libv2ray.aar"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.biometric:biometric:1.1.0")
}
