plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.chessteacher.feature.play"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 24
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    implementation(project(":core-chess"))
    implementation(project(":core-engine"))
    implementation(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
}
