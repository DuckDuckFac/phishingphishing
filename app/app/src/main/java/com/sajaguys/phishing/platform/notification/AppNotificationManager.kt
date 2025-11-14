package com.sajaguys.phishing.platform.notification

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.sajaguys.phishing.R
import android.app.Notification
import android.app.Notification.CATEGORY_SERVICE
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
        val notification = buildOngoing()
        
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
    
    /**
     * ForegroundService에서 사용할 Ongoing Notification 객체 생성
     */
    fun buildOngoing(): Notification {
        return NotificationCompat.Builder(context, NotificationChannelProvider.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("피싱피싱 출동!")
            .setContentText("실시간 전화를 탐지 중입니다.")
            .setCategory(CATEGORY_SERVICE)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
    }
    
    /**
     * Notification 제거
     */
    fun hideNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }
    
    /**
     * 스냅샷 복원 결과 알림 표시
     * @param isValid 복원 성공 여부
     * @param durationMs 오디오 길이 (밀리초)
     * @param errorMessage 오류 메시지 (실패 시)
     */
    fun showSnapshotResult(isValid: Boolean, durationMs: Long, errorMessage: String? = null) {
        val notification = NotificationCompat.Builder(context, NotificationChannelProvider.CHANNEL_ID)
            .setSmallIcon(if (isValid) android.R.drawable.stat_sys_upload_done else android.R.drawable.stat_notify_error)
            .setContentTitle(if (isValid) "✅ 스냅샷 복원 성공" else "⚠️ 스냅샷 복원 실패")
            .setContentText(
                if (isValid) {
                    "길이: ${durationMs / 1000}초 (${durationMs}ms)"
                } else {
                    errorMessage ?: "복원 실패"
                }
            )
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
        
        notificationManager.notify(SNAPSHOT_NOTIFICATION_ID, notification)
    }
    
    companion object {
        private const val NOTIFICATION_ID = 1
        private const val SNAPSHOT_NOTIFICATION_ID = 2
    }
}

