pluginManagement {
    repositories {
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

// Load local properties
val localProperties = java.util.Properties()
file("local.properties").inputStream().use { stream ->
    localProperties.load(stream)
}

logger.info("localProperties: $localProperties")

val artifactoryUsername: String = localProperties.getProperty("artifactoryUsername")
val artifactoryPassword: String = localProperties.getProperty("artifactoryPassword")

ext["artifactoryUsername"] = artifactoryUsername
ext["artifactoryPassword"] = artifactoryPassword
ext["artifactorySnapshotUrl"] = localProperties.getProperty("artifactorySnapshotUrl")
ext["artifactoryReleaseUrl"] = localProperties.getProperty("artifactoryReleaseUrl")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven {
            isAllowInsecureProtocol = true
            url = uri(ext["artifactorySnapshotUrl"] as String)
            credentials {
                username = artifactoryUsername
                password = artifactoryPassword
            }
        }
        maven {
            isAllowInsecureProtocol = true
            url = uri(ext["artifactoryReleaseUrl"] as String)
            credentials {
                username = artifactoryUsername
                password = artifactoryPassword
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "liveness-repo"
include(":FaceLivenessFrontend")
include(":FaceLivenessSDK")