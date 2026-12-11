pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // chesslib is published on JitPack only.
        maven("https://jitpack.io")
    }
}

rootProject.name = "ChessTeacher"

include(
    ":app",
    ":core-chess",
    ":core-engine",
    ":core-data",
    ":ui-theme",
    ":ui-board",
    ":feature-play",
)
