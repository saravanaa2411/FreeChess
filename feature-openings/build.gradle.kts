plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.kuttyknight.feature.openings"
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
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.core)

    // api: OpeningUiState holds core.data.opening and core.chess types.
    api(project(":core-data"))
    api(project(":core-chess"))
    // api: OpeningUiState holds a ui.board.BoardUiState.
    api(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
