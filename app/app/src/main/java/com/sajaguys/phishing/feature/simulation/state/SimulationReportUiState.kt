package com.sajaguys.phishing.feature.simulation.state

import com.sajaguys.phishing.data.model.SimulationReportResponse

/**
 * 시뮬레이션 리포트 UI 상태
 */
data class SimulationReportUiState(
    val isLoading: Boolean = false,
    val report: SimulationReportResponse? = null,
    val error: String? = null
)

