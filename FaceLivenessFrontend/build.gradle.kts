plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id ("de.undercouch.download")
    id("maven-publish")

}

version = "1.0.0-SNAPSHOT"

android {
    namespace = "io.ooru.face.liveness.frontend"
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
    buildFeatures {
        viewBinding = true
    }
}

project.extra["ASSET_DIR"] = projectDir.toString() + "/src/main/assets"
apply {
    from("download_tasks.gradle")
}

dependencies {

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
//    implementation("io.ooru.biometrics:faceliveness-sdk:${version}") {
//        isChanging = true
//    }
    implementation(project(":FaceLivenessSDK"))
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")

    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    // Navigation library
    val nav_version = "2.8.9"
    implementation("androidx.navigation:navigation-fragment-ktx:${nav_version}")
    implementation("androidx.navigation:navigation-ui-ktx:${nav_version}")

    // CameraX core library
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:${cameraxVersion}")

    // CameraX Camera2 extensions
    implementation("androidx.camera:camera-camera2:${cameraxVersion}")

    // CameraX Lifecycle library
    implementation("androidx.camera:camera-lifecycle:${cameraxVersion}")
    implementation("androidx.camera:camera-extensions:${cameraxVersion}")

    // CameraX View class
    implementation("androidx.camera:camera-view:${cameraxVersion}")

    // WindowManager
    implementation("androidx.window:window:1.3.0")

    // MediaPipe Library
    implementation("com.google.mediapipe:tasks-vision:0.10.14")

    // OkHttp for WebSocket
    implementation("com.squareup.okhttp3:okhttp:4.11.0")
}

// Access properties from project-level
val artifactoryUsername: String by project
val artifactoryPassword: String by project
val artifactorySnapshotUrl: String by project
val artifactoryReleaseUrl: String by project

val isSnapshot = version.toString().endsWith("SNAPSHOT")
val artifactoryUrl = if (isSnapshot) artifactorySnapshotUrl else artifactoryReleaseUrl
project.ext.set("artifactoryUrl", artifactoryUrl)


publishing {
    publications {
        create<MavenPublication>("aar") {
            groupId = "io.ooru.biometrics"
            artifactId = "faceliveness-frontend"
            version = project.version.toString()

            repositories {
                maven {
                    isAllowInsecureProtocol = true
                    logger.info("artifactoryUrl: ${project.ext.get("artifactoryUrl")}")
                    url = uri(project.ext.get("artifactoryUrl") as String)
                    credentials {
                        username = artifactoryUsername
                        password = artifactoryPassword
                    }
                }
            }

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}

tasks.register("buildAarLibraries") {
    dependsOn(":FaceLivenessSDK:assembleRelease")
}
