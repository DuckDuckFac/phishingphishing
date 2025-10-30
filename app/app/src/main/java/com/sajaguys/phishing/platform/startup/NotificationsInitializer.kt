package com.sajaguys.phishing.platform.startup

import android.content.Context
import androidx.startup.Initializer
import com.sajaguys.phishing.platform.notification.AppNotificationManager
import com.sajaguys.phishing.platform.notification.NotificationChannelProvider

/**
 * 앱 시작 시 알림 채널을 생성하고 ongoing notification을 표시하는 Initializer
 */
class NotificationsInitializer : Initializer<Unit> {
    
    override fun create(context: Context) {
        // 알림 채널 생성
        NotificationChannelProvider(context).ensureChannels()
        
        // 상시 알림 시작 (정책에 맞으면)
        // TODO: 권한 확인 후 표시할지 결정
        // AppNotificationManager(context).showOngoing()
        
        android.util.Log.d("NotificationsInitializer", "Notification channel created")
    }
    
    override fun dependencies(): List<Class<out Initializer<*>>> {
        return emptyList()
    }
}

