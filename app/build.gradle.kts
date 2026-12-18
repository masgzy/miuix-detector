import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// SemVer from this release on: 1.0.0-alpha.N are the public previews of the 1.0.0
// line. versionCode keeps increasing so installed builds upgrade in place.
val appVersionName = "1.0.0-alpha.4+sig"
val appVersionCode = 7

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

    // Signing credentials, in priority order — none of them live in the repository:
    //  1. Environment (GitHub Actions secrets: KEYSTORE_FILE / KEYSTORE_PASSWORD /
    //     KEY_ALIAS / KEY_PASSWORD, keystore decoded from KEYSTORE_BASE64 by the workflow)
    //  2. keystore/keystore.properties — local, gitignored convenience for dev builds
    //  3. Neither → the release APK stays unsigned
    signingConfigs {
        create("release") {
            val env = System.getenv()
            val envStore = env["KEYSTORE_FILE"]?.takeIf { it.isNotBlank() }
            val envPass = env["KEYSTORE_PASSWORD"]?.takeIf { it.isNotBlank() }
            val envAlias = env["KEY_ALIAS"]?.takeIf { it.isNotBlank() }
            val envKeyPass = env["KEY_PASSWORD"]?.takeIf { it.isNotBlank() }
            if (envStore != null && envPass != null && envAlias != null && envKeyPass != null) {
                storeFile = rootProject.file(envStore)
                storePassword = envPass
                keyAlias = envAlias
                keyPassword = envKeyPass
            } else {
                val props = Properties()
                val propFile = rootProject.file("keystore/keystore.properties")
                if (propFile.exists()) {
                    propFile.inputStream().use { props.load(it) }
                }
                if (!props.isEmpty) {
                    // storeFile resolves inside keystore/ (the properties file's own dir)
                    storeFile = File(rootProject.projectDir, "keystore/${props.getProperty("storeFile")}")
                    storePassword = props.getProperty("storePassword")
                    keyAlias = props.getProperty("keyAlias")
                    keyPassword = props.getProperty("keyPassword")
                }
            }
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
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
        create("ci") {
            initWith(getByName("release"))
            applicationIdSuffix = ".ci"
            versionNameSuffix = "-ci"
            matchingFallbacks += listOf("release")
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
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
