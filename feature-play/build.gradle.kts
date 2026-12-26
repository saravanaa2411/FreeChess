plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.kuttyknight.feature.play"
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
    // The system file picker and the share sheet, already used by the app module.
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.core)

    // api: PlayViewModel's public constructor takes a factory that gives an EngineManager.
    api(project(":core-engine"))
    // api: PlayViewModel's public constructor takes a core.chess.GameState.
    api(project(":core-chess"))
    // api: PlayUiState and GamesUiState hold core.data.game types.
    api(project(":core-data"))
    // api: PlayUiState's public field is a ui.board.BoardUiState.
    api(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    // The fake engine lives in core-engine test fixtures.
    testImplementation(testFixtures(project(":core-engine")))
}
