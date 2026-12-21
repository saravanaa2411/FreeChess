plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.chessteacher.feature.review"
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
    implementation(libs.kotlinx.coroutines.core)

    // api: ReviewGame holds core.chess and core.data.game types in its public fields.
    api(project(":core-chess"))
    api(project(":core-data"))
    // api: ReviewGame holds a ui.board.BoardUiState in its public field.
    api(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
