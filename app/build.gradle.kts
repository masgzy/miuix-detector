plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// SemVer from this release on: 1.0.0-alpha.1 is the first public preview of the
// 1.0.0 line. versionCode keeps increasing so installed builds upgrade in place.
val appVersionName = "1.0.0-alpha.1"
val appVersionCode = 4

android {
    namespace = "io.github.masgzy.miuixdetector"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.masgzy.miuixdetector"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    // The release keystore is intentionally committed: this app carries no secrets, and a
    // public, stable signing identity lets the GitHub-CI-built APKs upgrade in place.
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/miuix-detector.jks")
            storePassword = "miuix-detector"
            keyAlias = "miuix-detector"
            keyPassword = "miuix-detector"
        }
    }

    buildTypes {
        release {
            // Self-detection requires the bundled miuix classes to keep their original
            // names, so the release build must NOT be obfuscated. See proguard-rules.pro
            // for the belt-and-braces keep rules in case anyone rebuilds with R8 on.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            // Pure-Java fallback exists for this acceleration lib (same exclusion as
            // other miuix-based managers); keeps the APK lean.
            excludes += "lib/*/libandroidx.graphics.path.so"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // The detector is built with the very UI library it looks for.
    implementation(libs.miuix.ui)
    implementation(libs.miuix.preference)

    implementation(libs.kotlinx.coroutines.android)
}
