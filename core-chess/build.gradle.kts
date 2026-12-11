plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    implementation(libs.chesslib)

    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.junit4)
}
