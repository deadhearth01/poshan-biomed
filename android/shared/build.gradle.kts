plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

/**
 * Logic with no Android in it, as Kotlin Multiplatform. Today: the module 2 gaze engine, its
 * session plan and its analysis.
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
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}
