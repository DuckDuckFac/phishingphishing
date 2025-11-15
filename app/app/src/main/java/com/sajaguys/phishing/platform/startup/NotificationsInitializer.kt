package com.sajaguys.phishing.platform.startup

import android.content.Context
import androidx.startup.Initializer
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.sajaguys.phishing.core.settings.SettingsManager
import kotlinx.coroutines.flow.map
import com.sajaguys.phishing.platform.call.CallStateObserver
import com.sajaguys.phishing.platform.call.CallStateObserverImpl
import com.sajaguys.phishing.platform.notification.AppNotificationManager
import com.sajaguys.phishing.platform.notification.OngoingNotificationService
import com.sajaguys.phishing.platform.notification.NotificationChannelProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore("settings")

/**
 * 앱 시작 시 알림 채널을 생성하고 ongoing notification을 표시하는 Initializer
 */
class NotificationsInitializer : Initializer<Unit> {
    private companion object {
        // 테스트용 플래그: 앱이 포그라운드에 진입한 뒤 서비스 시작
        private const val FORCE_ONGOING_TEST: Boolean = false
    }
    
    override fun create(context: Context) {
        // 알림 채널 생성
        NotificationChannelProvider(context).ensureChannels()
        android.util.Log.d("NotificationsInitializer", "ensureChannels done")
        
        // 테스트: 앱이 포그라운드에 진입하면 포그라운드 서비스 시작
        if (FORCE_ONGOING_TEST) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    val hasPostNotifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) == PackageManager.PERMISSION_GRANTED
                    } else true
                    if (hasPostNotifications) {
                        OngoingNotificationService.start(context)
                        android.util.Log.d("NotificationsInitializer", "FORCE_ONGOING_TEST: foreground service started onStart")
                    } else {
                        android.util.Log.w("NotificationsInitializer", "FORCE_ONGOING_TEST: POST_NOTIFICATIONS not granted")
                    }
                    ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
                }
            })
        }

        // 권한 체크: READ_PHONE_STATE (필수), Android 13+ POST_NOTIFICATIONS (권장)
        val hasReadPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        val needsPostNotification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        if (!hasReadPhoneState) {
            android.util.Log.w(
                "NotificationsInitializer",
                "READ_PHONE_STATE not granted. Skipping call state observer."
            )
            return
        }

        val hasPostNotifications = !needsPostNotification ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        if (!hasPostNotifications) {
            android.util.Log.w(
                "NotificationsInitializer",
                "POST_NOTIFICATIONS not granted on Android 13+. Notification may not show."
            )
        }

        // 통화 상태를 감시하여 통화가 연결될 때만 ongoing 알림을 표시하고,
        // 통화가 종료되면 알림을 숨깁니다.
        val notificationManager = AppNotificationManager(context)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        
        // DataStore를 직접 사용하여 설정 값 읽기
        val settingsDataStore = context.settingsDataStore
        val isVoicePhishingEnabledFlow = settingsDataStore.data.map { preferences ->
            preferences[SettingsManager.VOICE_PHISHING_DETECTION_ENABLED_KEY] ?: true // 기본값: true
        }
        
        var callStateObserver: CallStateObserver? = null
        
        // 설정 값 변경을 감지하여 통화 감지 활성화/비활성화
        scope.launch {
            isVoicePhishingEnabledFlow.collect { isEnabled ->
                if (isEnabled) {
                    // 활성화: 통화 감지 시작
                    if (callStateObserver == null) {
                        try {
                            android.util.Log.d("NotificationsInitializer", "Registering CallStateObserverImpl (enabled)")
                            callStateObserver = CallStateObserverImpl(context) { state, _ ->
                                handleCallStateChange(
                                    context,
                                    state,
                                    needsPostNotification,
                                    notificationManager
                                )
                            }.also { it.start() }
                        } catch (sec: SecurityException) {
                            android.util.Log.e(
                                "NotificationsInitializer",
                                "SecurityException while registering call state observer: ${sec.message}"
                            )
                        }
                    }
                } else {
                    // 비활성화: 통화 감지 중지
                    callStateObserver?.stop()
                    callStateObserver = null
                    android.util.Log.d("NotificationsInitializer", "CallStateObserver stopped (disabled)")
                }
            }
        }
        
        android.util.Log.d("NotificationsInitializer", "Notification channel created")
    }
    
    override fun dependencies(): List<Class<out Initializer<*>>> {
        return emptyList()
    }
    
    /**
     * 통화 상태 변경 처리
     */
    private fun handleCallStateChange(
        context: Context,
        state: Int,
        needsPostNotification: Boolean,
        notificationManager: AppNotificationManager
    ) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING -> {
                val canNotify = !needsPostNotification ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                val isForeground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(
                    androidx.lifecycle.Lifecycle.State.STARTED
                )
                if (canNotify) {
                    if (isForeground) {
                        android.util.Log.d("NotificationsInitializer", "CALL_STATE_RINGING: start FGS (foreground)")
                        OngoingNotificationService.start(context)
                    } else {
                        android.util.Log.d("NotificationsInitializer", "CALL_STATE_RINGING: show ongoing (background)")
                        AppNotificationManager(context).showOngoing()
                    }
                } else {
                    android.util.Log.w("NotificationsInitializer", "CALL_STATE_RINGING: POST_NOTIFICATIONS not granted; skip")
                }
            }
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                val canNotify = !needsPostNotification ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                val isForeground = ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(
                    androidx.lifecycle.Lifecycle.State.STARTED
                )
                if (canNotify) {
                    if (isForeground) {
                        android.util.Log.d("NotificationsInitializer", "CALL_STATE_OFFHOOK: start FGS (foreground)")
                        OngoingNotificationService.start(context)
                    } else {
                        android.util.Log.d("NotificationsInitializer", "CALL_STATE_OFFHOOK: show ongoing (background)")
                        AppNotificationManager(context).showOngoing()
                    }
                } else {
                    android.util.Log.w("NotificationsInitializer", "CALL_STATE_OFFHOOK: POST_NOTIFICATIONS not granted; skip")
                }
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                OngoingNotificationService.stop(context)
                notificationManager.hideNotification()
                android.util.Log.d("NotificationsInitializer", "CALL_STATE_IDLE: service stopped & notification hidden")
            }
        }
    }
}

