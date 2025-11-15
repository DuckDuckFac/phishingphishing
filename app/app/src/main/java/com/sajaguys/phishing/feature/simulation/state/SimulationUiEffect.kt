package com.sajaguys.phishing.feature.simulation.state

/**
 * 시뮬레이션 단발성 효과
 */
sealed interface SimulationUiEffect {
    /**
     * 에러 메시지 표시
     */
    data class ShowError(val message: String) : SimulationUiEffect
    
    /**
     * 스크롤 맨 아래로
     */
    data object ScrollToBottom : SimulationUiEffect
    
    /**
     * 입력창 포커스
     */
    data object FocusInput : SimulationUiEffect
    
    /**
     * 리포트 화면으로 이동
     */
    data class NavigateToReport(val sessionId: String) : SimulationUiEffect
}

