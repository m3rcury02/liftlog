import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

/**
 * The release upload key never goes in the repo (SPEC 9). Locally it's read from
 * keystore.properties next to the root build file (git-ignored); in CI from environment
 * variables set from secrets. Without either, the release build is unsigned.
 * See docs/release/signing.md.
 */
val uploadKey: Map<String, String>? =
    run {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) {
            val p = Properties().apply { f.inputStream().use { load(it) } }
            mapOf(
                "storeFile" to p.getProperty("storeFile"),
                "storePassword" to p.getProperty("storePassword"),
                "keyAlias" to p.getProperty("keyAlias"),
                "keyPassword" to p.getProperty("keyPassword"),
            )
        } else {
            System.getenv("UPLOAD_STORE_FILE")?.let {
                mapOf(
                    "storeFile" to it,
                    "storePassword" to System.getenv("UPLOAD_STORE_PASSWORD").orEmpty(),
                    "keyAlias" to System.getenv("UPLOAD_KEY_ALIAS").orEmpty(),
                    "keyPassword" to System.getenv("UPLOAD_KEY_PASSWORD").orEmpty(),
                )
            }
        }
    }

android {
    namespace = "io.github.m3rcury02.liftlog"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.m3rcury02.liftlog"
        minSdk = 26
        targetSdk = 37
        // Bump both for every Play upload: versionCode must always increase.
        versionCode = 3
        versionName = "1.2.0"
    }

    signingConfigs {
        // A fixed debug key kept in the repo, so every build (any machine, CI) installs over the last
        // one and keeps the phone's data. Debug only; the release upload key never goes in the repo.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (uploadKey != null) {
            create("release") {
                storeFile = rootProject.file(uploadKey.getValue("storeFile"))
                storePassword = uploadKey.getValue("storePassword")
                keyAlias = uploadKey.getValue("keyAlias")
                keyPassword = uploadKey.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            if (uploadKey != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        // Room's MigrationTestHelper reads the exported schemas as assets. Robolectric sees the debug
        // variant's assets, so they go there: debug builds only, never release.
        // The conversion prompt, for "Copy conversion prompt" (SPEC 8 screen 6).
        getByName("main").assets.srcDir("$rootDir/prompts")
        getByName("debug").assets.srcDir("$projectDir/schemas")
        // The lifter's real plan and history, for "Load sample backup" (debug builds only).
        getByName("debug").assets.srcDir("$rootDir/examples")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("liftlog.repoRoot", rootDir.absolutePath)
                // Screenshots of every screen (./gradlew :androidApp:testDebugUnitTest -Pscreenshots --tests '*Screenshots*'),
                // written to androidApp/build/screenshots. Off by default to keep CI fast.
                it.systemProperty("liftlog.screenshots", (project.findProperty("screenshots") != null).toString())
                it.systemProperty("liftlog.screenshotDir", layout.buildDirectory.dir("screenshots").get().asFile.absolutePath)
            }
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.play.services.auth)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
}
