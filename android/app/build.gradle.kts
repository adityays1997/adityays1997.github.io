import java.util.Properties

plugins {
    id("com.android.application")
}

// Signing key: CI writes it from the repository secrets (ANDROID_KEYSTORE_BASE64 etc.)
// into ../signing so every build is signed with the same key and updates install over each other.
val signingDir: File = rootDir.resolve("signing")
val signingProps = Properties().apply {
    val f = signingDir.resolve("signing.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
val hasSigningKey = signingDir.resolve("toolbox.jks").isFile && signingProps.getProperty("storePassword") != null

val buildNumber: Int = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.github.adityays1997.toolbox"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.adityays1997.toolbox"
        minSdk = 29
        targetSdk = 36
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        if (hasSigningKey) {
            create("toolbox") {
                storeFile = signingDir.resolve("toolbox.jks")
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasSigningKey) signingConfigs.getByName("toolbox") else signingConfigs.getByName("debug")
            vcsInfo { include = false }
        }
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources {
        // Keep wasm, fonts and gzip bundles uncompressed so they stream straight from the APK.
        noCompress += listOf("wasm", "gz", "woff2", "woff", "ttf", "png", "jpg", "data")
    }
}
