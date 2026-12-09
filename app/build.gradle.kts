plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "ai.fd.thinklet.app.catrecorder"
    compileSdk {
        // Compose 1.13（BOM 2026.12.00）が 37.1 以上を求める
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "ai.fd.thinklet.app.catrecorder"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // ./gradlew createDebugUnitTestCoverageReport でユニットテストのカバレッジ（JaCoCo）を出す
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        noCompress += "tflite"
    }
    installation {
        // installDebug で権限をまとめて付与し、入れ直すたびに権限の確認をしなくて済むようにする
        installOptions += "-g"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    // CameraX
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)

    // LiteRT（GPU で動かすため litert-gpu も入れる）
    implementation(libs.litert)
    implementation(libs.litert.gpu)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

ktlint {
    verbose.set(true)
}

// YOLO26 のモデル（AGPL-3.0）はリポジトリに含めないため、ビルドの前に置かれているかを確かめる
val checkModel by tasks.registering {
    description = "Checks that the YOLO26 model exported by scripts/export_model.py is in the assets."
    val model = layout.projectDirectory.file("src/main/assets/yolo26n_float16.tflite").asFile
    doLast {
        if (!model.exists()) {
            throw GradleException(
                "${model.path} is missing. Run `uv run scripts/export_model.py` at the repository root (see README).",
            )
        }
    }
}

tasks.named("preBuild") { dependsOn(checkModel) }
