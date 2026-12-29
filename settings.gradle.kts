pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "factotum"

include(":core", ":data", ":android", ":windows")

// Room checks its queries while compiling, with a SQLite of its own that every build unpacks again and none removes.
// Here instead of the shared temp folder, without the copies earlier builds left: one still loaded stays until the next.
rootDir.resolve("build/tmp/room-sqlite").let { temp ->
    temp.listFiles()?.forEach { it.delete() }
    temp.mkdirs()
    System.setProperty("org.sqlite.tmpdir", temp.path)
}
