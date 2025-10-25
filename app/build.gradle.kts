plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.ai3"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.ai3"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    buildFeatures {
        mlModelBinding = true
    }
}

dependencies {

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    // TensorFlow Lite for on-device inference
    implementation("org.tensorflow:tensorflow-lite:2.12.0")
    // Optional: support library for TensorFlow Lite helpers (image processing, metadata)
    implementation("org.tensorflow:tensorflow-lite-support:0.4.3")

    // CameraX (core + camera2 + lifecycle + view) for camera capture
    implementation("androidx.camera:camera-core:1.2.3")
    implementation("androidx.camera:camera-camera2:1.2.3")
    implementation("androidx.camera:camera-lifecycle:1.2.3")
    implementation("androidx.camera:camera-view:1.2.3")
    // CameraX Video support
    implementation("androidx.camera:camera-video:1.2.3")

    // ML Kit Face Detection
    implementation("com.google.mlkit:face-detection:16.1.5")

    // CardView (needed for androidx.cardview.widget.CardView attributes)
    implementation("androidx.cardview:cardview:1.0.0")
    implementation(libs.tensorflow.lite.metadata)

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}