package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.SttResult
import java.io.File

/**
 * STT 변환을 수행하는 Repository 인터페이스
 */
interface SttRepository {
    /**
     * 음성 파일을 텍스트로 변환
     * @param audioFile WAV 포맷 오디오 파일 (16kHz, 16bit PCM 권장)
     * @return STT 변환 결과
     */
    suspend fun transcribeAudio(audioFile: File): Result<SttResult>
    
    /**
     * 모델 초기화 여부 확인
     */
    fun isModelLoaded(): Boolean
}



