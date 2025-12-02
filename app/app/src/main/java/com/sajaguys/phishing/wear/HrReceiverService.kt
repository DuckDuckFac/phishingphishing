package com.sajaguys.phishing.wear

import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.sajaguys.phishing.shared.Paths

/**
 * 워치로부터 실시간 심박 데이터를 수신하는 폰 리스너 서비스
 * 
 * 워치에서 전송한 심박 데이터를 수신하여 UI 업데이트 또는 로깅에 사용합니다.
 * 
 * 사용 방법:
 * 1. AndroidManifest.xml에 서비스 등록
 * 2. 심박 데이터 수신 시 onHeartRateReceived 콜백 호출
 * 3. LiveData/StateFlow로 UI에 전달
 */
class HrReceiverService : WearableListenerService() {
    
    companion object {
        private const val TAG = "HrReceiverService"
        
        /**
         * 심박 데이터 수신 콜백
         * UI에서 이 콜백을 구독하여 실시간 심박 데이터를 표시할 수 있습니다.
         */
        var onHeartRateReceived: ((Int) -> Unit)? = null
    }

    override fun onMessageReceived(event: MessageEvent) {
        super.onMessageReceived(event)
        
        Log.d(TAG, "Message received: path=${event.path}")
        
        when (event.path) {
            Paths.HR_LIVE -> handleHeartRate(event)
        }
    }
    
    /**
     * 심박 데이터 처리
     */
    private fun handleHeartRate(event: MessageEvent) {
        val bpmString = event.data?.decodeToString() ?: return
        val bpm = bpmString.toIntOrNull() ?: return
        
        Log.i(TAG, "Heart rate received: $bpm BPM")
        
        // 콜백 호출
        onHeartRateReceived?.invoke(bpm)
    }
}





