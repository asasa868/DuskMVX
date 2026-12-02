import org.gradle.api.initialization.resolve.RepositoriesMode

rootProject.name = "Dusk"
include(":dawn")
include(":auto-service-ksp")
include(":examples:modules:app")
include(":examples:modules:login")
include(":examples:modules:main-compose")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { setUrl("https://maven.google.com") }
        maven { setUrl("https://jitpack.io") }
    }
}

buildscript {
    repositories {
        google()
        mavenLocal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)


    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { setUrl("https://maven.google.com") }
        maven { setUrl("https://jitpack.io") }
    }
}