plugins {
    alias(libs.plugins.kotlin.jvm)
    // The fake engine is a test fixture, so feature-play tests can use it too.
    `java-test-fixtures`
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    // api: public move features of a candidate come from core-chess.
    api(project(":core-chess"))

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
