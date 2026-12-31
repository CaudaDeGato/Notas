plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.notas.offline.saf"
    compileSdk { version = release(libs.versions.compileSdk.get().toInt()) { minorApiLevel = libs.versions.compileSdkMinor.get().toInt() } }
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
}

dependencies {
    implementation(libs.core.ktx)
    api(project(":core:arquivos"))
}
