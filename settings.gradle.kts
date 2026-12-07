// Co-authored-by: Claude Opus 5.5 <noreply@anthropic.com>
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // Maven Central answers "429 Too Many Requests" to busy CI runners, which failed builds
        // at random. Google's mirror of Maven Central serves the same files without that limit,
        // so it is tried first; Maven Central stays as the fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Maven Central answers "429 Too Many Requests" to busy CI runners, which failed builds
        // at random. Google's mirror of Maven Central serves the same files without that limit,
        // so it is tried first; Maven Central stays as the fallback.
        maven("https://maven-central.storage-download.googleapis.com/maven2/") {
            name = "MavenCentralGoogleMirror"
        }
        mavenCentral()
    }
}

rootProject.name = "Roam"
include(":app")
 