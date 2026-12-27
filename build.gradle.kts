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
        // Two letters, as `da` for :data's Android tests: Robolectric names folders after whole tests, and Windows
        // opens no database whose path passes 260 characters. A checkout too deep even so keeps the shared folder.
        val temp = rootDir.resolve("build/t/${module.first()}${name.removePrefix("test").take(1).lowercase()}")
        if (temp.path.length < 64) {
            // As a provider's words, not a system property: an input would tie the cached results to this folder.
            jvmArgumentProviders += CommandLineArgumentProvider { listOf("-Djava.io.tmpdir=$temp") }
            doFirst {
                runCatching { delete(temp) }
                temp.mkdirs()
            }
            doLast { runCatching { delete(temp) } }
        }
    }
}
