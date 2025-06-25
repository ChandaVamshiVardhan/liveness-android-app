// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.download) apply false
}

// Do not apply compose plugin at root level
buildscript {
    repositories {
        google()
        mavenCentral()
    }
}

val localProperties = java.util.Properties()
file("local.properties").inputStream().use { stream ->
    localProperties.load(stream)
}

allprojects {
    ext {
        set("artifactoryUsername", localProperties.getProperty("artifactoryUsername"))
        set("artifactoryPassword", localProperties.getProperty("artifactoryPassword"))
        set("artifactorySnapshotUrl", localProperties.getProperty("artifactorySnapshotUrl"))
        set("artifactoryReleaseUrl", localProperties.getProperty("artifactoryReleaseUrl"))
    }
}