package com.sajaguys.phishing.shared

/**
 * 워치와 폰 간 통신에 사용되는 경로 상수
 * 두 모듈에서 동일하게 참조
 */
object Paths {
    /** 폰 → 워치: 보이스피싱 의심 경고 */
    const val ALERT = "/phish/alert"
    
    /** 폰 → 워치: 경고 화면 닫기 */
    const val ALERT_DISMISS = "/phish/alert/dismiss"
    
    /** 폰 → 워치: 연속 심박 측정 시작 */
    const val HR_START = "/hr/start"
    
    /** 폰 → 워치: 연속 심박 측정 중지 */
    const val HR_STOP = "/hr/stop"
    
    /** 워치 → 폰: 실시간 심박 데이터 */
    const val HR_LIVE = "/hr/live"
}





