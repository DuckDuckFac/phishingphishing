package com.sajaguys.phishing.feature.phishingtypes.state

/**
 * 주요 사기 유형 화면의 UI State
 */
data class PhishingTypesUiState(
    /**
     * 확장된 항목의 ID (null이면 모두 닫힘)
     */
    val expandedItemId: Int? = null,
    /**
     * 검색어
     */
    val searchQuery: String = ""
) {
    companion object {
        fun initial() = PhishingTypesUiState(
            expandedItemId = null,
            searchQuery = ""
        )
    }
}

