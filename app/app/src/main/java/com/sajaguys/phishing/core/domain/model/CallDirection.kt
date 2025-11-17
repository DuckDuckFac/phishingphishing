package com.sajaguys.phishing.core.domain.model

import android.provider.CallLog

/**
 * 통화 방향
 */
enum class CallDirection(val displayName: String) {
    INCOMING("수신"),
    OUTGOING("발신"),
    MISSED("부재중");
    
    companion object {
        fun fromCallType(callType: Int): CallDirection {
            return when (callType) {
                CallLog.Calls.INCOMING_TYPE -> INCOMING
                CallLog.Calls.OUTGOING_TYPE -> OUTGOING
                CallLog.Calls.MISSED_TYPE -> MISSED
                else -> MISSED
            }
        }
    }
}

