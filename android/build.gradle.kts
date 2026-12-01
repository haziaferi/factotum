// AGP 9 compiles Kotlin itself; the Compose plugin adds the Compose compiler.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.hazia.factotum"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.hazia.factotum"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.0.1"
    }

    // Personal use only, sideloaded, never distributed (owner, 2026-10-05): every build is signed with
    // Tendril's shared debug key, committed on purpose so any checkout can update the installed app.
    // Its password is public, so anyone could sign an update to this package; that is accepted here.
    // The key can never change without an uninstall, which loses the app's data.
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("keystores/my-shared-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        // No applicationIdSuffix: only debug builds are installed, and the installed id is com.hazia.factotum.
        release {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    // The host tests run on Robolectric, which needs the merged resources and manifest.
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":data"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.material.color.utilities)

    testImplementation(kotlin("test-junit"))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// tools/apicheck.py follows a call on a library class (androidx, Kotlin) up to the platform class
// that declares it, so it reads the class jars the debug APK is built from, listed here.
val apicheckClasspath = tasks.register("apicheckClasspath") {
    val jars = configurations.named("debugRuntimeClasspath").map { config ->
        config.incoming.artifactView {
            attributes { attribute(Attribute.of("artifactType", String::class.java), "android-classes-jar") }
        }.files
    }
    inputs.files(jars)
    val out = layout.buildDirectory.file("apicheck-classpath.txt")
    outputs.file(out)
    doLast { out.get().asFile.writeText(jars.get().files.joinToString("\n") { it.absolutePath }) }
}
