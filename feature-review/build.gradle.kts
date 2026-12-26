plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.kuttyknight.feature.review"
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

    // api: ReviewGame holds core.chess and core.data.game types in its public fields.
    api(project(":core-chess"))
    api(project(":core-data"))
    // api: ReviewViewModel takes an EngineManager and the state holds analysis types.
    api(project(":core-engine"))
    // api: ReviewGame holds a ui.board.BoardUiState in its public field.
    api(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    // The fake engine lives in core-engine test fixtures.
    testImplementation(testFixtures(project(":core-engine")))
}
