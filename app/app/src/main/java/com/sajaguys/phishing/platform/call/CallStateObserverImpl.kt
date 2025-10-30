package com.sajaguys.phishing.platform.call

import android.content.Context
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Android 전화 상태 감시 구현체
 * API 31+ : TelephonyCallback 사용
 * API 31 미만 : PhoneStateListener 사용
 */
class CallStateObserverImpl(
    private val context: Context,
    private val onCallStateChanged: (state: Int, phoneNumber: String?) -> Unit
) : CallStateObserver {
    
    private var telephonyManager: TelephonyManager? = null
    
    @Suppress("DEPRECATION")
    private var legacyListener: PhoneStateListener? = null
    
    private var callback: TelephonyCallback? = null
    
    override fun start() {
        telephonyManager = ContextCompat.getSystemService(
            context,
            TelephonyManager::class.java
        )
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // API 31+ : TelephonyCallback 사용
            callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    onCallStateChanged(state, null)
                }
            }.also {
                telephonyManager?.registerTelephonyCallback(
                    context.mainExecutor,
                    it
                )
            }
        } else {
            // API 31 미만 : PhoneStateListener 사용
            legacyListener = object : PhoneStateListener() {
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    onCallStateChanged(state, phoneNumber)
                }
            }.also {
                telephonyManager?.listen(it, PhoneStateListener.LISTEN_CALL_STATE)
            }
        }
    }
    
    override fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            callback?.let {
                telephonyManager?.unregisterTelephonyCallback(it)
            }
        } else {
            legacyListener?.let {
                telephonyManager?.listen(it, PhoneStateListener.LISTEN_NONE)
            }
        }
        
        callback = null
        legacyListener = null
    }
}

