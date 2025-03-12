import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
}

android {
    namespace = "io.ooru.face.liveliness.sdk"
    compileSdk = 35

    defaultConfig {
        minSdk = 26

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {

    implementation("androidx.core:core-ktx:1.15.0")
    implementation(platform("org.jetbrains.kotlin:kotlin-bom:1.8.22"))
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")


    // CameraX core library
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:${cameraxVersion}")

    // CameraX Camera2 extensions
    implementation("androidx.camera:camera-camera2:${cameraxVersion}")

    // CameraX Lifecycle library
    implementation("androidx.camera:camera-lifecycle:${cameraxVersion}")

    // CameraX View class
    implementation("androidx.camera:camera-view:${cameraxVersion}")


    // MediaPipe Library
    implementation("com.google.mediapipe:tasks-vision:0.10.14")

    implementation("com.squareup.okhttp3:okhttp:4.11.0")

    implementation("com.opencsv:opencsv:4.1")

}

val localPropertiesFile = rootProject.file("${projectDir}/../local.properties")
val localProperties = Properties()
logger.info("localPropertiesFile: $localPropertiesFile")

if (localPropertiesFile.exists()) {
    logger.info("Loading properties from: $localPropertiesFile")
    localPropertiesFile.inputStream().use { stream ->
        localProperties.load(stream)
    }
} else {
    logger.warn("Properties file does not exist: $localPropertiesFile")
}

publishing {
    publications {
        create<MavenPublication>("aar") {
            groupId = "io.ooru.biometrics"
            artifactId = "faceliveness-sdk"
            version = "1.0.0-SNAPSHOT"

            logger.info("artifactId: $artifactId")
            logger.info("artifactVersion: $version")
            val isSnapshot = version.toString().endsWith("SNAPSHOT")
            logger.info("isSnapshot: $isSnapshot")
            val artifactoryUrl: String = (if (isSnapshot)
                localProperties["artifactorySnapshotUrl"]
            else
                localProperties["artifactoryReleaseUrl"]) as String? ?: ""
            logger.info("artifactoryUrl: $artifactoryUrl")
            project.ext.set("artifactoryUrl", artifactoryUrl)
            afterEvaluate {
                from(components["release"])
            }
        }
    }
    repositories {
        maven {
            isAllowInsecureProtocol = true
            logger.info("artifactoryUrl: ${project.ext.get("artifactoryUrl")}")
            url = uri(project.ext.get("artifactoryUrl") as String)
            credentials {
                username = localProperties["artifactoryUsername"] as String? ?: ""
                password = localProperties["artifactoryPassword"] as String? ?: ""
            }
        }
    }
}