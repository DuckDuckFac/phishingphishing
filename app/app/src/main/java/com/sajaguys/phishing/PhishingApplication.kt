package com.sajaguys.phishing

import android.app.Application
import com.sajaguys.phishing.core.data.ml.PhishingOrtRunner
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class PhishingApplication : Application() {

    @Inject
    lateinit var phishingOrtRunner: PhishingOrtRunner

    override fun onCreate() {
        super.onCreate()

        // ONNX 모델 초기화
        try {
            phishingOrtRunner.init(this)
            android.util.Log.d("PhishingApplication", "ONNX 모델 초기화 완료")
        } catch (e: Exception) {
            android.util.Log.e("PhishingApplication", "ONNX 모델 초기화 실패: ${e.message}", e)
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        phishingOrtRunner.close()
    }
}
