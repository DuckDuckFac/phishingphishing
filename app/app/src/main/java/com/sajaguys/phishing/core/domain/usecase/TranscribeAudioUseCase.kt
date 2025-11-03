package com.sajaguys.phishing.core.domain.usecase

import com.sajaguys.phishing.core.domain.model.SttResult
import com.sajaguys.phishing.core.domain.repository.SttRepository
import java.io.File
import javax.inject.Inject

/**
 * 음성 파일을 텍스트로 변환하는 UseCase
 */
class TranscribeAudioUseCase @Inject constructor(
    private val sttRepository: SttRepository
) {
    /**
     * 음성 파일을 텍스트로 변환
     * @param audioFile WAV 포맷 오디오 파일 (16kHz, 16bit PCM 권장)
     * @return STT 변환 결과
     */
    suspend operator fun invoke(audioFile: File): Result<SttResult> {
        return sttRepository.transcribeAudio(audioFile)
    }
    
    /**
     * 모델 로드 상태 확인
     */
    fun isModelLoaded(): Boolean = sttRepository.isModelLoaded()
}



