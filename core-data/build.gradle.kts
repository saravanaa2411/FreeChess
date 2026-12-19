plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
}

android {
    namespace = "io.github.saravanaa2411.chessteacher.core.data"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 24
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

// Every schema version goes into the repo, so a later version can migrate from it.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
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
    // api: ChessDatabase is a RoomDatabase, so its users need the Room types too.
    api(libs.androidx.room.runtime)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.datastore.preferences)
    // api: SavedGame exposes a core.chess.Color.
    api(project(":core-chess"))
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    // Test only: the bot audit checks the bot labels against the one StrengthLabels table.
    testImplementation(project(":core-engine"))
}
