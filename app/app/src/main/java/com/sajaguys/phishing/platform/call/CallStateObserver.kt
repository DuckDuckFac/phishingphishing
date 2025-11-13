package com.sajaguys.phishing.platform.call

/**
 * 전화 상태를 관찰하는 인터페이스
 */
interface CallStateObserver {
    /**
     * 전화 상태 감시 시작
     */
    fun start()
    
    /**
     * 전화 상태 감시 중지
     */
    fun stop()
}

