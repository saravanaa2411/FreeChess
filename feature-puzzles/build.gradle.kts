plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.saravanaa2411.kuttyknight.feature.puzzles"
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

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Robolectric looks for its Android jar in the local Maven folder, and that lookup fails when
// the home folder has a space in its path. So Gradle hands Robolectric a copy in the build
// folder, which has no spaces.
val robolectricJar: Configuration by configurations.creating
dependencies {
    robolectricJar("org.robolectric:android-all-instrumented:16-robolectric-13921718-2-i7")
}

val robolectricDeps by tasks.registering(Copy::class) {
    from(robolectricJar)
    into(layout.buildDirectory.dir("robolectric-deps"))
}

tasks.withType<Test>().configureEach {
    dependsOn(robolectricDeps)
    systemProperty(
        "robolectric.dependency.dir",
        layout.buildDirectory.dir("robolectric-deps").get().asFile.absolutePath,
    )
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.core)

    // api: PuzzleUiState holds core.data puzzle types and core.chess types.
    api(project(":core-data"))
    api(project(":core-chess"))
    // EngineManager checks my mistake positions. No new dependency; local module only.
    implementation(project(":core-engine"))
    // api: PuzzleUiState holds a ui.board.BoardUiState.
    api(project(":ui-board"))
    implementation(project(":ui-theme"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // The fake engine lives in core-engine test fixtures.
    testImplementation(testFixtures(project(":core-engine")))
}
