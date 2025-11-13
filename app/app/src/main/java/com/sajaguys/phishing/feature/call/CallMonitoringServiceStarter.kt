package com.sajaguys.phishing.feature.call

import android.content.Context
import android.content.Intent

fun Context.startCallMonitoringService() {
    val intent = Intent(this, CallMonitoringService::class.java)
    startService(intent)
}



