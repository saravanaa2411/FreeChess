plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Debug and CI builds use arm64-v8a only. Add -PallAbis=true for all three ABIs.
val allAbis = providers.gradleProperty("allAbis").map(String::toBoolean).getOrElse(false)

android {
    namespace = "io.github.saravanaa2411.chessteacher"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.saravanaa2411.chessteacher"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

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

    buildFeatures {
        compose = true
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

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.core)
    testImplementation(testFixtures(project(":core-engine")))
}
