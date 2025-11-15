package com.sajaguys.phishing.feature.simulation.state

/**
 * 시뮬레이션 UI 이벤트
 */
sealed interface SimulationUiEvent {
    /**
     * 메시지 전송
     */
    data class SendMessage(val text: String) : SimulationUiEvent
    
    /**
     * 입력 텍스트 변경
     */
    data class UpdateInputText(val text: String) : SimulationUiEvent
    
    /**
     * 대화 초기화
     */
    data object ResetConversation : SimulationUiEvent
    
    /**
     * 동의 완료
     */
    data object ConsentGiven : SimulationUiEvent
    
    /**
     * 시뮬레이션 시작
     */
    data object StartSimulation : SimulationUiEvent
    
    /**
     * 시뮬레이션 시작 (opening_lines 포함)
     */
    data class StartSimulationWithOpeningLines(
        val sessionId: String,
        val openingLines: String
    ) : SimulationUiEvent
    
    /**
     * 체크포인트 선택지 선택
     */
    data class SelectCheckpointChoice(
        val checkpointId: String,
        val choiceId: String
    ) : SimulationUiEvent
}

