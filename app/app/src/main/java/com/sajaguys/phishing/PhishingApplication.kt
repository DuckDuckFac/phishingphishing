package com.sajaguys.phishing

import android.app.Application
import com.sajaguys.phishing.core.data.ml.PhishingOrtRunner
import com.sajaguys.phishing.platform.call.UntruncContext
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PhishingApplication : Application() {

    @Inject
    lateinit var phishingOrtRunner: PhishingOrtRunner

    override fun onCreate() {
        super.onCreate()

        android.util.Log.i("PhishingApplication", "=== 앱 시작 ===")

        // UntruncContext 강제 초기화 (가장 먼저)
        try {
            android.util.Log.i("PhishingApplication", "UntruncContext 초기화 시도...")
            val isAvailable = UntruncContext.isLibraryAvailable()
            android.util.Log.i("PhishingApplication", "UntruncContext 초기화 완료")
            android.util.Log.i("PhishingApplication", "untrunc 라이브러리 사용 가능: $isAvailable")
            
            if (!isAvailable) {
                android.util.Log.e("PhishingApplication", "⚠️ WARNING: untrunc 라이브러리가 로드되지 않았습니다!")
                android.util.Log.e("PhishingApplication", "스냅샷 복구 기능이 작동하지 않을 수 있습니다.")
            }
        } catch (e: Exception) {
            android.util.Log.e("PhishingApplication", "❌ UntruncContext 초기화 실패", e)
            android.util.Log.e("PhishingApplication", "예외 타입: ${e.javaClass.name}")
            android.util.Log.e("PhishingApplication", "예외 메시지: ${e.message}")
            e.printStackTrace()
        }

        // ONNX 모델 초기화
        try {
            phishingOrtRunner.init(this)
            android.util.Log.d("PhishingApplication", "ONNX 모델 초기화 완료")
        } catch (e: Exception) {
            android.util.Log.e("PhishingApplication", "ONNX 모델 초기화 실패: ${e.message}", e)
        }
        
        android.util.Log.i("PhishingApplication", "=== 앱 초기화 완료 ===")
    }

    override fun onTerminate() {
        super.onTerminate()
        phishingOrtRunner.close()
    }
}
