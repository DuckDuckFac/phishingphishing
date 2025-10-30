package com.sajaguys.phishing.platform.notification

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * 앱의 ongoing notification을 관리하는 클래스
 */
class AppNotificationManager(private val context: Context) {
    
    private val notificationManager: NotificationManager by lazy {
        ContextCompat.getSystemService(
            context,
            NotificationManager::class.java
        )!!
    }
    
    /**
     * Ongoing notification 표시
     */
    fun showOngoing() {
        val notification = NotificationCompat.Builder(context, NotificationChannelProvider.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("피싱피싱 출동!")
            .setContentText("실시간 전화를 탐지 중입니다.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
    
    /**
     * Notification 제거
     */
    fun hideNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }
    
    companion object {
        private const val NOTIFICATION_ID = 1
    }
}

