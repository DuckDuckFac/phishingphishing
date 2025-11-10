package com.sajaguys.phishing.feature.countermeasure.state

/**
 * 대처방안 화면의 UI State
 */
data class CountermeasureUiState(
    /**
     * 현재 페이지 (1, 2, 3)
     */
    val currentPage: Int = 1
) {
    companion object {
        fun initial() = CountermeasureUiState(
            currentPage = 1
        )
    }
}

