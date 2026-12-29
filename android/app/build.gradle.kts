import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    // Untracked, machine-local. Holds the SDK path and the Appwrite backend config.
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }

    // Optional untracked override, for when you want backend config kept apart from the
    // SDK path — same keys, higher precedence.
    val secrets = rootProject.file("secrets.properties")
    if (secrets.exists()) secrets.inputStream().use { load(it) }
}

/**
 * Resolves a build-time setting, most specific source first.
 *
 *   -P on the command line  ->  environment variable  ->  local/secrets.properties  ->  default
 *
 * The environment step is what lets CI configure a build without writing a file: Gradle
 * property `poshan.appwrite.projectId` maps to `POSHAN_APPWRITE_PROJECTID`. Nothing in this
 * chain reads a committed file, so the repository carries no backend of its own.
 */
fun prop(key: String, fallback: String): String {
    val env = System.getenv(key.replace('.', '_').uppercase())
    return (findProperty(key) as String?)
        ?: env?.takeIf { it.isNotBlank() }
        ?: localProps.getProperty(key)
        ?: fallback
}

android {
    namespace = "com.teamposhan.biomed"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.teamposhan.biomed"
        minSdk = 24
        targetSdk = 36
        versionCode = 65
        versionName = "0.46.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        // The two kinds of processor phones have. Emulators need x86_64, 13 MB that no phone
        // uses: debug builds include it, and -Pposhan.abis=x86_64 makes any build for one.
        ndk { abiFilters += prop("poshan.abis", "arm64-v8a,armeabi-v7a").split(",") }

        buildConfigField("String", "APPWRITE_ENDPOINT", "\"${prop("poshan.appwrite.endpoint", "https://cloud.appwrite.io/v1")}\"")
        buildConfigField("String", "APPWRITE_PROJECT_ID", "\"${prop("poshan.appwrite.projectId", "poshan-dev")}\"")
        buildConfigField("String", "APPWRITE_DATABASE_ID", "\"${prop("poshan.appwrite.databaseId", "poshan_db")}\"")
        buildConfigField("boolean", "APPWRITE_ENABLED", prop("poshan.appwrite.enabled", "false"))

        // The OAuth callback scheme has to appear in the manifest, and it embeds the
        // project id. Injected from the same resolved property rather than hardcoded, so
        // the committed manifest carries no specific backend.
        manifestPlaceholders["appwriteProjectId"] =
            prop("poshan.appwrite.projectId", "poshan-dev")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            buildConfigField("boolean", "DEV_TOOLS", "true")
            ndk { abiFilters += "x86_64" }
        }
        release {
            // Developer mode is for whoever builds and tests the app, not for the store.
            buildConfigField("boolean", "DEV_TOOLS", "false")
            // Drops the code nothing calls, most of it icons and library code. The rules for what is
            // looked up by name are in proguard-rules.pro. Resources are not shrunk: the pictures
            // are found by name too, and a missing one would only show on a phone.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }

        // What to put on a phone. Same code as debug and the same signing key, so it
        // installs over a debug build, but not debuggable: Android runs debuggable apps
        // without most of its optimisations, and Compose is hit hardest.
        create("preview") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "DEV_TOOLS", "true")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        // android.util.Log and friends return defaults instead of throwing in JVM tests.
        unitTests.isReturnDefaultValues = true
        // Robolectric screens tests need the real drawables and strings.
        unitTests.isIncludeAndroidResources = true
        // The page tests are slow; test classes do not share anything, so run them side by side.
        unitTests.all { it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 3) }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":shared"))

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.appwrite.sdk)
    // Only for the phone's own "Turn on location?" question. The place itself is found without it.
    implementation(libs.play.services.location)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mediapipe.tasks)
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
