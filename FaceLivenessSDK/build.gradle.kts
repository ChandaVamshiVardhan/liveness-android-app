plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("maven-publish")
}

version = "1.0.0-SNAPSHOT"

android {
    namespace = "io.ooru.face.liveness.sdk"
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
    // Apache POI for Excel handling
    implementation("org.apache.poi:poi:5.2.3")
    implementation("org.apache.poi:poi-ooxml:5.2.3")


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
            artifactId = "faceliveness-sdk"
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



