package com.sajaguys.phishing

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.sajaguys.phishing.core.data.ml.PhishingOrtRunner
import com.sajaguys.phishing.platform.call.CallMonitor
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

        // 통화 상태 감지 시작 (READ_PHONE_STATE 권한이 있는 경우에만)
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_PHONE_STATE
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            CallMonitor.start(this)
            android.util.Log.d("PhishingApplication", "CallMonitor started")
        } else {
            android.util.Log.w("PhishingApplication", "READ_PHONE_STATE permission not granted, CallMonitor not started")
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        CallMonitor.stop(this)
        phishingOrtRunner.close()
    }
}
