plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 }
}
java { targetCompatibility = JavaVersion.VERSION_17; sourceCompatibility = JavaVersion.VERSION_17 }

dependencies {
    api(project(":core:arquivos"))
    api(libs.kotlinx.serialization.json)
    implementation(libs.commonmark)
    testImplementation(libs.kotlin.test.junit5)
}

tasks.test { useJUnitPlatform() }
