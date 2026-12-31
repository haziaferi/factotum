import java.time.Duration

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

// Bundled SQLite, Conscrypt and Robolectric unpack their native libraries into `java.io.tmpdir`, and Windows
// deletes no DLL that is still loaded, so every run left its copies in the temp folder all projects share.
// Each test task has its own instead, on the project's drive, emptied once the processes that loaded them are gone.
subprojects {
    val module = name
    tasks.withType<Test>().configureEach {
        // Gradle sets none: a test that waits for what never comes would hold up every later build.
        timeout = Duration.ofMinutes(30)

        // Two letters, as `da` for :data's Android tests: Robolectric names folders after whole tests, and Windows
        // opens no database whose path passes 260 characters. For a checkout too deep even so, a folder of its own
        // in the shared one, emptied alike.
        val letters = "${module.first()}${name.removePrefix("test").take(1).lowercase()}"
        val near = rootDir.resolve("build/t/$letters")
        val temp = if (near.path.length < 64) near
            else File(System.getProperty("java.io.tmpdir"), "factotum-${Integer.toHexString(rootDir.path.hashCode())}-$letters")
        // As a provider's words, not a system property: an input would tie the cached results to this folder.
        jvmArgumentProviders += CommandLineArgumentProvider { listOf("-Djava.io.tmpdir=$temp") }
        doFirst {
            runCatching { delete(temp) }
            temp.mkdirs()
        }
        doLast { runCatching { delete(temp) } }
    }
}
