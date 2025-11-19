import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    id("kotlin-kapt")
    id("dagger.hilt.android.plugin")
}

android {
    namespace = "com.sajaguys.phishing"
    compileSdk = 35

    // local.properties 읽기
    val properties = Properties()
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        FileInputStream(localPropertiesFile).use { properties.load(it) }
    }

    defaultConfig {
        applicationId = "com.sajaguys.phishing"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // local.properties에서 읽기
        val kakaoKey = properties.getProperty("KAKAO_APP_KEY", "YOUR_KEY_HERE")
        val baseUrl = properties.getProperty("BASE_URL", "http://10.0.2.2:8080")
        val apiKey = properties.getProperty("x-api-key", "")

        // manifestPlaceholders 설정
        manifestPlaceholders["KAKAO_APP_KEY"] = kakaoKey

        // BuildConfig 설정
        buildConfigField("String", "KAKAO_APP_KEY", "\"$kakaoKey\"")
        buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
        buildConfigField("String", "API_KEY", "\"$apiKey\"")
        
        // CMake 설정 (Whisper JNI)
        externalNativeBuild {
            cmake {
                cppFlags += listOf(
                    "-std=c++17",
                    "-fno-finite-math-only"
                )
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DCMAKE_BUILD_TYPE=Release"
                )
            }
        }
    }
    
    // ✅ Flavor 분리: 에뮬레이터(x86_64) / 실기기(arm64-v8a)
    flavorDimensions += "target"
    
    productFlavors {
        create("emu") {
            dimension = "target"
            ndk { abiFilters += listOf("x86_64") }       // 에뮬레이터용
        }
        create("device") {
            dimension = "target"
            ndk { abiFilters += listOf("arm64-v8a") }    // 실기기용
        }
    }

    signingConfigs {
        create("release") {
            // CI/CD 환경에서는 환경변수 사용, 로컬에서는 local.properties 사용
            val keystoreFile = System.getenv("KEYSTORE_FILE") ?: properties.getProperty("KEYSTORE_FILE")
            val keystorePassword = System.getenv("KEYSTORE_PASSWORD") ?: properties.getProperty("KEYSTORE_PASSWORD")
            val keyAlias = System.getenv("KEY_ALIAS") ?: properties.getProperty("KEY_ALIAS", "phishing-key")
            val keyPassword = System.getenv("KEY_PASSWORD") ?: properties.getProperty("KEY_PASSWORD")

            if (keystoreFile != null && keystorePassword != null && keyPassword != null) {
                storeFile = file(keystoreFile)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(

getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 프로덕션 서명 설정 사용 (ECDSA P-384)
            // 환경변수가 없으면 debug 키로 폴백
            signingConfig = if (signingConfigs.findByName("release")?.storeFile?.exists() == true) {
                signingConfigs.getByName("release")
            } else {
                println("Warning: Release signing config not found, using debug key")
                signingConfigs.getByName("debug")
            }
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
        buildConfig = true // BuildConfig  생성
    }
    
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

// Kapt 설정
kapt {
    correctErrorTypes = true
}

dependencies {
    // --- AndroidX / Compose ---
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.lifecycle:lifecycle-process:2.7.0")
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation("androidx.compose.material:material-icons-extended")
    
    // Notification support
    
    
    // ONNX Runtime for ML inference (Android AAR)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")
    
    // Room database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    kapt("androidx.room:room-compiler:2.6.1")
    
    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    
    // Hilt for dependency injection
    implementation("com.google.dagger:hilt-android:2.48")
    kapt("com.google.dagger:hilt-compiler:2.48")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")
    
    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    
    // Whisper.cpp Android 라이브러리 (미리 컴파일된 버전)
    // TODO: 공식 whisper-android 라이브러리가 Maven에 배포되면 추가
    // 현재는 JNI를 직접 구현하거나, GitHub에서 AAR 파일 다운로드 필요
    
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
    testImplementation("org.mockito:mockito-core:5.11.0")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // --- Kakao SDK ---
    implementation("com.kakao.sdk:v2-all:2.18.0")

    // --- 네트워킹 / 통신 ---
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // --- Navigation / DataStore ---
    implementation("androidx.navigation:navigation-compose:2.7.6")
    
    // App Startup
    implementation("androidx.startup:startup-runtime:1.1.1")

    implementation("com.moizhassan.ffmpeg:ffmpeg-kit-16kb:6.0.0")
    
    // Wearable support (폰 → 워치 통신)
    implementation("com.google.android.gms:play-services-wearable:18.2.0")
}

// Tasks for CI/CD to extract version information
tasks.register("printVersionName") {
    doLast {
        println(android.defaultConfig.versionName)
    }
}

tasks.register("printVersionCode") {
    doLast {
        println(android.defaultConfig.versionCode)
    }
}
