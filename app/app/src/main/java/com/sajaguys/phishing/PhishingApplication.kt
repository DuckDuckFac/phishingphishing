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

        // CallMonitor는 PermissionRequester에서 권한 부여 후 시작됨
        // (Application onCreate 시점에는 권한이 아직 없을 수 있음)
    }

    override fun onTerminate() {
        super.onTerminate()
        CallMonitor.stop(this)
        phishingOrtRunner.close()
    }
}
