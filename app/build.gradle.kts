plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.download)
}
version = "1.0.0-SNAPSHOT"

android {
    namespace = "io.ooru.face.liveness.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.ooru.face.liveness.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        multiDexEnabled = true
        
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
    lint {
        abortOnError = false
        checkReleaseBuilds = false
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
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
//    implementation("io.ooru.biometrics:faceliveness-frontend:${version}") {
//        isChanging = true
//    }

    implementation(project(":FaceLivenessFrontend"))

    // Navigation library
    val nav_version = "2.8.9"
    implementation("androidx.navigation:navigation-fragment-ktx:${nav_version}")
    implementation("androidx.navigation:navigation-ui-ktx:${nav_version}")

    // WindowManager
    implementation("androidx.window:window:1.3.0")

    // Unit testing
    testImplementation("junit:junit:4.13.2")

    // Instrumented testing
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    implementation("androidx.multidex:multidex:2.0.1")

}

tasks.register("buildAarLibraries") {
    dependsOn(":FaceLivenessSDK:assembleRelease")
    dependsOn(":FaceLivenessFrontend:assembleRelease")
}
