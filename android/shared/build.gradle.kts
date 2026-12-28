plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Everything the app knows and decides, with no Android in it, as Kotlin Multiplatform: the
 * records, the question banks, scoring, WHO growth tables, nutrition, vaccines, vitamin D, the
 * skin reading, the report, the words in every language and the watching game's gaze engine.
 * The Android app around it has the screens, the camera, storage and backup.
 *
 * The JVM target is what makes the engine testable in seconds and measurable on real gaze
 * data (see tools/gaze-validation). The iOS targets are off by default because they download
 * a 200 MB compiler; `-Pposhan.ios=true` turns them on, which proves the code is portable.
 */
kotlin {
    androidLibrary {
        namespace = "com.teamposhan.biomed.shared"
        compileSdk = 36
        minSdk = 24
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    if (providers.gradleProperty("poshan.ios").orNull == "true") {
        iosArm64()
        iosSimulatorArm64()
    }
    sourceSets {
        commonMain.dependencies { api(libs.kotlinx.serialization.json) }
        // The two Java platforms answer the few questions about clocks and dates the same way.
        androidMain { kotlin.srcDir("src/javaMain/kotlin") }
        jvmMain { kotlin.srcDir("src/javaMain/kotlin") }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
