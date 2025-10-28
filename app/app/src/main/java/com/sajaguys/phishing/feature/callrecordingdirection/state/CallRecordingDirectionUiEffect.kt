package com.sajaguys.phishing.feature.callrecordingdirection.state

/**
 * UI에서 발생하는 부수 효과(Effect)
 * 
 * 한 번만 실행되는 액션 (토스트, 다이얼로그, 네비게이션 등)
 */
sealed class CallRecordingDirectionUiEffect {
    /**
     * 에러 메시지 표시
     */
    data class ShowError(val message: String) : CallRecordingDirectionUiEffect()
    
    /**
     * 성공 메시지 표시
     */
    data class ShowSuccess(val message: String) : CallRecordingDirectionUiEffect()
    
    /**
     * 설정 완료 후 메인 화면으로 이동
     */
    object NavigateToHome : CallRecordingDirectionUiEffect()
    
    /**
     * 다음 단계로 이동
     */
    object NavigateToNextStep : CallRecordingDirectionUiEffect()
}
