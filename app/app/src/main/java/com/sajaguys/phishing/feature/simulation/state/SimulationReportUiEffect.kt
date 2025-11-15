package com.sajaguys.phishing.feature.simulation.state

/**
 * 시뮬레이션 리포트 단발성 효과
 */
sealed interface SimulationReportUiEffect {
    /**
     * 에러 메시지 표시
     */
    data class ShowError(val message: String) : SimulationReportUiEffect
}

