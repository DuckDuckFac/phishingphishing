package com.sajaguys.phishing.platform.call

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.sajaguys.phishing.platform.notification.OngoingNotificationService
import com.sajaguys.phishing.platform.notification.AppNotificationManager
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.Lifecycle

/**
 * 전화 앱의 알림을 감지하여 통화 상태를 유추하는 리스너
 * 사용자는 설정에서 "알림 접근"을 수동 허용해야 동작합니다.
 */
class CallNotificationListener : NotificationListenerService() {

    private val dialerPackages = setOf(
        "com.samsung.android.incallui",
        "com.samsung.android.dialer",
        "com.samsung.android.app.telephonyui",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.server.telecom"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "Notification listener connected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (!dialerPackages.contains(pkg) && sbn.notification.category != Notification.CATEGORY_CALL) return

        val category = sbn.notification.category
        Log.d(TAG, "Posted from $pkg, category=$category, id=${sbn.id}")

        // 일부 기기에서 CATEGORY_CALL 미설정 케이스 존재 → 패키지만으로도 트리거
        val looksLikeCall = category == Notification.CATEGORY_CALL || dialerPackages.contains(pkg)
        if (looksLikeCall) {
            val isForeground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (isForeground) {
                OngoingNotificationService.start(this)
                Log.d(TAG, "Dialer notif detected -> start FGS (foreground)")
            } else {
                AppNotificationManager(this).showOngoing()
                Log.d(TAG, "Dialer notif detected -> show ongoing (background)")
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        if (!dialerPackages.contains(pkg) && sbn.notification.category != Notification.CATEGORY_CALL) return

        val category = sbn.notification.category
        Log.d(TAG, "Removed from $pkg, category=$category, id=${sbn.id}")

        val looksLikeCall = category == Notification.CATEGORY_CALL || dialerPackages.contains(pkg)
        if (looksLikeCall) {
            OngoingNotificationService.stop(this)
            AppNotificationManager(this).hideNotification()
            Log.d(TAG, "Dialer notif removed -> stop service & hide notif")
        }
    }

    companion object {
        private const val TAG = "CallNotifListener"
    }
}


