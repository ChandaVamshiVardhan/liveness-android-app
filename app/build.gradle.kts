plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id ("de.undercouch.download")
}

android {
    namespace = "io.ooru.face.liveness.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.ooru.face.liveness.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

// import DownloadMPTasks task
project.extra["ASSET_DIR"] = projectDir.toString() + "/src/main/assets"
apply {
    from("download_tasks.gradle")
}

dependencies {

    // Kotlin lang
    implementation("androidx.core:core-ktx:1.15.0")

    // App compat and UI things
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation(project(":FaceLivenessSDK"))

    // Navigation library
    val nav_version = "2.8.7"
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

    // Unit testing
    testImplementation("junit:junit:4.13.2")

    // Instrumented testing
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")

    // MediaPipe Library
    implementation("com.google.mediapipe:tasks-vision:0.10.14")
}