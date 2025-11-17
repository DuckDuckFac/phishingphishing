package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.TodayCallResponse

/**
 * 오늘 통화 내역 조회 Repository 인터페이스
 */
interface TodayCallRepository {
    /**
     * 오늘의 통화 내역을 조회합니다.
     * @return 오늘의 통화 내역 응답
     * @throws SecurityException READ_CALL_LOG 권한이 없을 경우
     */
    suspend fun getTodayCalls(): TodayCallResponse
}

