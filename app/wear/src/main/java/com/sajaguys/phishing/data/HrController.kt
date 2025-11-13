package com.sajaguys.phishing.data

import android.content.Context
import android.util.Log
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import com.google.android.gms.wearable.Wearable
import com.sajaguys.phishing.shared.Paths
import kotlinx.coroutines.*
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.tasks.await

/**
 * 워치에서 심박수를 연속으로 측정하고 폰으로 전송하는 컨트롤러
 * 
 * Health Services API를 사용하여 실시간 심박 데이터를 수집하고,
 * Wearable Data Layer를 통해 폰으로 전송합니다.
 */
object HrController {
    
    private const val TAG = "HrController"
    
    private var measureJob: Job? = null
    private var measureCallback: MeasureCallback? = null
    
    /**
     * 심박수 업데이트 콜백 (UI에서 구독 가능)
     */
    var onHeartRateUpdate: ((Int) -> Unit)? = null
    
    /**
     * 심박 연속 측정 시작
     * 
     * @param ctx Android Context
     */
    fun start(ctx: Context) {
        if (measureJob?.isActive == true) {
            Log.w(TAG, "Measurement already running")
            return
        }
        
        Log.i(TAG, "Starting heart rate measurement")
        
        measureJob = CoroutineScope(Dispatchers.Default).launch {
            try {
                val healthClient = HealthServices.getClient(ctx)
                val measureClient = healthClient.measureClient
                
                // 심박 측정 가능 여부 확인
                val capabilities = measureClient.getCapabilitiesAsync().await()
                val supportsHeartRate = capabilities.supportedDataTypesMeasure.contains(DataType.HEART_RATE_BPM)
                
                if (supportsHeartRate.not()) {
                    Log.e(TAG, "Heart rate measurement not supported on this device")
                    return@launch
                }
                
                // 측정 콜백 설정
                val callback = object : MeasureCallback {
                    override fun onAvailabilityChanged(
                        dataType: DeltaDataType<*, *>,
                        availability: Availability
                    ) {
                        Log.d(TAG, "Availability changed: $availability")
                    }
                    
                    override fun onDataReceived(data: DataPointContainer) {
                        // 심박 데이터 추출
                        val heartRateData = data.getData(DataType.HEART_RATE_BPM)
                        heartRateData.forEach { dataPoint ->
                            // 심박수 값 추출 (Double로 반환됨)
                            val bpmValue = dataPoint.value
                            val bpm = when {
                                bpmValue is Double -> bpmValue.toInt()
                                else -> {
                                    // 타입 변환 시도
                                    try {
                                        bpmValue.toString().toDoubleOrNull()?.toInt() ?: 0
                                    } catch (e: Exception) {
                                        Log.w(TAG, "Failed to parse heart rate value: $bpmValue")
                                        0
                                    }
                                }
                            }
                            
                            if (bpm > 0) {
                                Log.d(TAG, "Heart rate: $bpm BPM")
                                // UI 업데이트 콜백 호출
                                onHeartRateUpdate?.invoke(bpm)
                                // 폰으로 전송
                                sendHrToPhone(ctx, bpm)
                            }
                        }
                    }
                }
                
                measureCallback = callback
                
                // 측정 시작
                measureClient.registerMeasureCallback(
                    DataType.HEART_RATE_BPM,
                    callback
                )
                
                Log.i(TAG, "Heart rate measurement started successfully")
                
            } catch (e: Exception) {
                Log.e(TAG, "Error starting heart rate measurement", e)
            }
        }
    }
    
    /**
     * 심박 연속 측정 중지
     * 
     * @param ctx Android Context
     */
    fun stop(ctx: Context) {
        Log.i(TAG, "Stopping heart rate measurement")
        
        measureJob?.cancel()
        measureJob = null
        
        // UI 업데이트 콜백 초기화
        onHeartRateUpdate?.invoke(0)
        
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val healthClient = HealthServices.getClient(ctx)
                val measureClient = healthClient.measureClient
                
                measureCallback?.let { callback ->
                    measureClient.unregisterMeasureCallbackAsync(
                        DataType.HEART_RATE_BPM,
                        callback
                    ).await()
                }
                
                measureCallback = null
                
                Log.i(TAG, "Heart rate measurement stopped successfully")
                
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping heart rate measurement", e)
            }
        }
    }
    
    /**
     * 심박 데이터를 폰으로 전송
     * 
     * @param ctx Android Context
     * @param bpm 심박수 (분당 박동 수)
     */
    private fun sendHrToPhone(ctx: Context, bpm: Int) {
        val msgClient = Wearable.getMessageClient(ctx)
        val nodeClient = Wearable.getNodeClient(ctx)
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val nodes = nodeClient.connectedNodes.await()
                
                if (nodes.isEmpty()) {
                    Log.w(TAG, "No connected nodes found")
                    return@launch
                }
                
                val payload = bpm.toString().encodeToByteArray()
                
                nodes.forEach { node ->
                    val nodeId = node.id
                    val nodeName = node.displayName ?: "Unknown"
                    msgClient.sendMessage(nodeId, Paths.HR_LIVE, payload).await()
                    Log.d(TAG, "Sent HR data to phone: $bpm BPM (node: $nodeName)")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error sending heart rate to phone", e)
            }
        }
    }
}

