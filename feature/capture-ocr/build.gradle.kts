plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.experimentoslcs.wikilocal.captureocr"
    compileSdk { version = release(libs.versions.compileSdk.get().toInt()) { minorApiLevel = libs.versions.compileSdkMinor.get().toInt() } }
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
}

dependencies {
    api(project(":core:index-graph"))
    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit4)
}
