package com.sajaguys.phishing.core.domain.model

import java.time.Instant

/**
 * 채팅 메시지 도메인 모델
 * 
 * @property id 메시지 고유 ID
 * @property text 메시지 내용
 * @property isUser 사용자 메시지 여부 (true: 사용자, false: 상대방)
 * @property createdAt 메시지 생성 시각
 * @property turnCount 대화 턴 카운트
 */
data class ChatMessage(
    val id: String,
    val text: String,
    val isUser: Boolean,
    val createdAt: Instant,
    val turnCount: Int
)

