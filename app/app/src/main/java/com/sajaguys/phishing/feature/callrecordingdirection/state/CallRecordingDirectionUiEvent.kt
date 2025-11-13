package com.sajaguys.phishing.feature.callrecordingdirection.state

/**
 * 사용자의 액션(UI Event)
 * 
 * 화면에서 발생하는 사용자 액션을 정의
 */
sealed class CallRecordingDirectionUiEvent {
    /**
     * "다음" 버튼 클릭
     */
    object NextClicked : CallRecordingDirectionUiEvent()
    
    /**
     * "이전" 버튼 클릭 (뒤로 가기)
     */
    object BackClicked : CallRecordingDirectionUiEvent()
    
    /**
     * 첫 번째 화면에서 다음 단계로 이동
     */
    object ProceedToNextStep : CallRecordingDirectionUiEvent()
    
    /**
     * 설정 완료
     */
    object CompleteSetup : CallRecordingDirectionUiEvent()
}
