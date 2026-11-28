pluginManagement {
    repositories {
        google()
        // Google's Maven Central mirror, ahead of mavenCentral(): CI runners and some
        // networks get rate-limited (HTTP 429) by repo.maven.apache.org.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "miuix-detector"
include(":app")
