plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Debug and CI builds use arm64-v8a only. Add -PallAbis=true for all three ABIs.
val allAbis = providers.gradleProperty("allAbis").map(String::toBoolean).getOrElse(false)

// Short git commit hash for the debug timing report; "unknown" when git is not there.
fun gitCommitHash(): String = try {
    val process = ProcessBuilder("git", "rev-parse", "--short", "HEAD")
        .directory(rootDir)
        .redirectErrorStream(true)
        .start()
    val text = process.inputStream.bufferedReader().use { it.readText() }.trim()
    process.waitFor()
    text.ifEmpty { "unknown" }
} catch (e: Exception) {
    "unknown"
}

android {
    namespace = "io.github.saravanaa2411.kuttyknight"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.saravanaa2411.kuttyknight"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        // Debug timing report shows the commit that built the app.
        buildConfigField("String", "GIT_COMMIT", "\"${gitCommitHash()}\"")

        // Debug and CI builds ship arm64 only, to keep the APK near 100 MB.
        // Build the other ABIs with: ./gradlew assembleDebug -PallAbis=true
        ndk {
            abiFilters += if (allAbis) {
                listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            } else {
                listOf("arm64-v8a")
            }
        }
    }

    signingConfigs {
        // Shared DEBUG-ONLY key for local and CI debug builds. It is NOT the release key.
        // Because every debug build uses this key, a new debug APK installs over an older
        // debug APK. See keystore/README.md. The release key is never stored in this repo.
        getByName("debug") {
            storeFile = rootProject.file("keystore/freechess-debug-only-not-release.keystore")
            storePassword = "android"
            keyAlias = "freechess-debug-only"
            keyPassword = "android"
        }
    }

    // Future release signing. The release key and its passwords come from the
    // environment (GitHub secrets in CI). Without them, release builds stay unsigned.
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_FILE")
    val releaseStorePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
    val releaseKeyAlias = System.getenv("RELEASE_KEY_ALIAS")
    val releaseKeyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    val hasReleaseKey = listOf(releaseKeystore, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
        .all { !it.isNullOrBlank() }
    if (hasReleaseKey) {
        signingConfigs.create("release") {
            storeFile = rootProject.file(releaseKeystore!!)
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // The engine binary is launched from nativeLibraryDir, so it must exist as a file.
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.process)

    implementation(project(":ui-theme"))
    implementation(project(":core-data"))
    implementation(project(":feature-play"))
    implementation(project(":feature-review"))
    implementation(project(":feature-puzzles"))
    implementation(project(":feature-openings"))

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(testFixtures(project(":core-engine")))
}
