plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The signing key is never stored in the repository. GitHub Actions supplies it from encrypted secrets,
// and the build stops without it, so a build can never be signed with a debug key.
val releaseKeystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "app.flump.klickdock"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.flump.klickdock"
        minSdk = 24
        targetSdk = 34
        // A release tag such as v0.2.0 sets both numbers. Test builds are named like 0.2.0-test.5 (latest release plus a test number).
        // The code is release * 1000 + test number, so 0.2.0-test.5 sits above 0.2.0 and below 0.2.1 and installs over the release.
        val tagVersion = System.getenv("APP_VERSION")
        val parts = tagVersion?.substringBefore("-")?.split(".")?.mapNotNull { it.toIntOrNull() }
        val testNumber = tagVersion?.substringAfter("-test.", "")?.toIntOrNull() ?: 0
        versionCode = if (parts != null && parts.size == 3) (parts[0] * 10000 + parts[1] * 100 + parts[2]) * 1000 + minOf(testNumber, 999)
                      else System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = tagVersion ?: "0.1.0"
    }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // The interface is shared with other platforms later, so it lives in the top-level web/ folder.
    sourceSets { getByName("main") { assets.srcDirs("../../web") } }
}

dependencies {
    implementation("androidx.webkit:webkit:1.13.0")
    // Camera screen for the password vault (scan a card, scan an authenticator QR code). Both readers run on the phone, no Google Play services needed.
    implementation("androidx.activity:activity:1.8.2")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
