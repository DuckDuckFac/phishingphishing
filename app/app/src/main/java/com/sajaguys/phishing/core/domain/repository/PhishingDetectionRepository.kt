package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.PhishingResult

interface PhishingDetectionRepository {
    /**
     * 2단계 피싱 탐지 수행
     * 
     * @param text 분석할 텍스트
     * @return PhishingResult 상세 분석 결과
     */
    suspend fun detect(text: String): PhishingResult
    
    /**
     * 빠른 피싱 탐지 (1단계만)
     * 
     * @param text 분석할 텍스트
     * @return 피싱 확률 (0-100)
     */
    suspend fun detectQuick(text: String): Float
}
