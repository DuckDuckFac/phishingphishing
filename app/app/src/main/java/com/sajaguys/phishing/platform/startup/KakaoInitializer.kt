package com.sajaguys.phishing.platform.startup

import android.content.Context
import androidx.startup.Initializer
import com.kakao.sdk.common.KakaoSdk
import com.sajaguys.phishing.BuildConfig

/**
 * 앱 시작 시 카카오 SDK를 초기화하는 Initializer
 */
class KakaoInitializer : Initializer<Unit> {
    
    override fun create(context: Context) {
        KakaoSdk.init(context, BuildConfig.KAKAO_APP_KEY)
        android.util.Log.d("KakaoInitializer", "Kakao SDK initialized")
    }
    
    override fun dependencies(): List<Class<out Initializer<*>>> {
        return emptyList()
    }
}

