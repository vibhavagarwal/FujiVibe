plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.fujivibe"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fujivibe"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // MediaPipe's native library is 11 to 23 MB per ABI; a phone needs only arm64. A 32-bit or x86
        // device or emulator will not install this build (add its ABI here if one is ever needed).
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    // MediaPipe memory-maps the bundled face model, which needs it stored uncompressed in the APK.
    androidResources {
        noCompress += "tflite"
    }

    // Every FilmSimulation reads a committed, derived LUT from derived-luts/ (ADR 0005/0007/0010);
    // the unmodified third-party pack in gitignored raw-assets/ is only needed to re-bake them,
    // so it is not bundled. derived-luts/LICENSE.md (the CC BY-NC-SA attribution) ships with them.
    sourceSets {
        getByName("main") {
            resources.srcDir(rootProject.layout.projectDirectory.dir("derived-luts"))
        }
    }
}

dependencies {
    implementation(project(":render"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.exifinterface)

    // On-device face detection for the Rembrandt look (ADR 0015): MediaPipe runs the same BlazeFace model
    // the look was tuned with on a laptop, bundled in assets/, with no network and no Play services.
    implementation(libs.mediapipe.tasks.vision)

    testImplementation(libs.junit.jupiter)
    // Android's own org.json is only a stub in plain unit tests.
    testImplementation("org.json:json:20240303")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
