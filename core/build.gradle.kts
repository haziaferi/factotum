plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.hazia.factotum.core"
        compileSdk = libs.versions.compileSdk.get().toInt()
        minSdk = libs.versions.minSdk.get().toInt()
        withHostTest {}
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            // Recurrence works in local dates and times (ADR 04); nothing else in :core needs a library.
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// A file the desktop tests read from the repository (ShorthandCasesTest): without it here, a change to it
// alone leaves the tests up to date, or green from the build cache.
tasks.named<Test>("desktopTest") {
    inputs.file("../docs/screens/t1/shorthand-cases.jsonl").withPathSensitivity(PathSensitivity.RELATIVE)
}
