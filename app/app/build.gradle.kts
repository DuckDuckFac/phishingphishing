import java.util.Properties
import java.io.FileInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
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
        // local.properties에서 읽기 (먼저!)
        val kakaoKey = properties.getProperty("KAKAO_APP_KEY", "YOUR_KEY_HERE")
        val baseUrl = properties.getProperty("BASE_URL", "http://10.0.2.2:8080")
    
        // manifestPlaceholders 설정
        manifestPlaceholders["KAKAO_APP_KEY"] = kakaoKey
    
        // BuildConfig 설정
        buildConfigField("String", "KAKAO_APP_KEY", "\"$kakaoKey\"")
        buildConfigField("String", "BASE_URL", "\"$baseUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        buildConfig = true  // ← 추가 필수!
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)

    // 카카오 소셜 로그인 SDK
    implementation("com.kakao.sdk:v2-all:2.18.0")
    
    // 백엔드 API 통신 (JWT 토큰 받기 위해 필요)
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    
    // 화면 이동 (로그인 화면 → 메인 화면)
    implementation("androidx.navigation:navigation-compose:2.7.6")
    
    // 토큰 저장 (DataStore 사용)
    implementation("androidx.datastore:datastore-preferences:1.0.0")
}