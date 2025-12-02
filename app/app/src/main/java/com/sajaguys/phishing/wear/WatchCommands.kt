package com.sajaguys.phishing.wear

import com.sajaguys.phishing.shared.Paths

/**
 * 워치로 보이스피싱 경고 알림 전송
 * 
 * @param m WatchMessenger 인스턴스
 * @param level 위험 등급 (예: "HIGH", "MEDIUM", "LOW")
 * @param reason 의심 사유 (예: "금융기관 사칭 키워드", "개인정보 요구")
 */
suspend fun notifyWearAlert(m: WatchMessenger, level: String, reason: String) {
    m.sendJson(
        Paths.ALERT,
        mapOf(
            "level" to level,
            "reason" to reason,
            "ts" to System.currentTimeMillis()
        )
    )
}

/**
 * 워치에서 연속 심박 측정 시작 명령 전송
 * 
 * @param m WatchMessenger 인스턴스
 * @param callStartTs 통화 시작 타임스탬프
 */
suspend fun startHrOnWear(m: WatchMessenger, callStartTs: Long) {
    m.sendJson(
        Paths.HR_START,
        mapOf(
            "callStartTs" to callStartTs,
            "sampling" to "continuous"
        )
    )
}

/**
 * 워치에서 연속 심박 측정 중지 명령 전송
 * 
 * @param m WatchMessenger 인스턴스
 */
suspend fun stopHrOnWear(m: WatchMessenger) {
    m.send(Paths.HR_STOP, ByteArray(0))
}

/**
 * 워치 경고 화면 닫기
 */
suspend fun dismissWearAlert(m: WatchMessenger) {
    m.send(Paths.ALERT_DISMISS, ByteArray(0))
}





