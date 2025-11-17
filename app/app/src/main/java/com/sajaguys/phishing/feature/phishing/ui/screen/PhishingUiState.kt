package com.sajaguys.phishing.feature.phishing.ui.screen

import com.sajaguys.phishing.core.domain.phishing.PhishingResult

data class PhishingUiState(
    val transcript: String = "안녕하세요 금융감독원입니다. 고객님 계좌에 이상거래가 감지되어 긴급히 연락드렸습니다. 지금 즉시 본인인증을 하셔야 합니다",
    val isLoading: Boolean = false,
    val result: PhishingResult? = null,
    val errorMessage: String? = null
)


