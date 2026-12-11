plugins {
    alias(libs.plugins.android.library)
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
}
