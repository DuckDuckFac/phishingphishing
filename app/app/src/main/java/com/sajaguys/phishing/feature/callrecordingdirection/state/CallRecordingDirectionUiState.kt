package com.sajaguys.phishing.feature.callrecordingdirection.state

/**
 * 자동 통화 녹음 설정 화면의 UI State
 * 
 * 화면의 현재 상태를 저장하는 데이터 클래스
 */
data class CallRecordingDirectionUiState(
    /**
     * 현재 진행 중인 단계
     * 1: 첫 번째 화면 (통화 앱 안내)
     * 2: 두 번째 화면 (녹음 방식 선택)
     * 3: 세 번째 화면 (저장 위치 선택)
     * 4: 네 번째 화면 (활성화)
     */
    val currentStep: Int = 1,
    
    /**
     * 첫 번째 화면 표시 여부
     */
    val showIntroScreen: Boolean = true,
    
    /**
     * 다음 단계로 진행 가능 여부
     */
    val canProceed: Boolean = true
) {
    companion object {
        fun initial() = CallRecordingDirectionUiState(
            currentStep = 1,
            showIntroScreen = true,
            canProceed = true
        )
    }
}
