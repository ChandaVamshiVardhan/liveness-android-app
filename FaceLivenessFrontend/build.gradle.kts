plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("de.undercouch.download") version "5.4.0"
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

    implementation("androidx.core:core-ktx:1.12.0") // Keep compatible version
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation(project(":FaceLivenessSDK")) // Stays as a project because it's in this repo

    // --- CORRECTED AAR DEPENDENCIES ---
    implementation("io.ooru.biometrics.sdk:facesdk:1.0.0-SNAPSHOT")
    implementation("io.ooru.biometrics.sdk:commons:1.0.0-SNAPSHOT")
    implementation("io.ooru.biometrics.sdk:users:1.0.0-SNAPSHOT")
    // ---

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")

    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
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

    implementation("com.google.android.gms:play-services-location:21.2.0")

    // OpenCV dependency - use the same one as FaceSDK
    implementation("io.ooru.biometrics.sdk:opencv:4.10.0-SNAPSHOT") {
        isChanging = true
    }

    // Networking dependencies for transaction upload
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Coroutines for async operations
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // ViewModel and LiveData
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.7.0")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.7.0")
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