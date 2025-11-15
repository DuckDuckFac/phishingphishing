package com.sajaguys.phishing.data.model

/**
 * 체크포인트 선택지 모델
 */
data class CheckpointChoice(
    val id: String,
    val label: String
)

/**
 * 체크포인트 모델
 */
data class Checkpoint(
    val id: String,
    val phase: Int? = null,
    val choices: List<CheckpointChoice>
)

