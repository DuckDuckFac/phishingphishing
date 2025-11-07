package com.sajaguys.phishing.core.domain.repository

import com.sajaguys.phishing.core.domain.model.ChatMessage

/**
 * 채팅 Repository 인터페이스
 * 실제 API 연동 시 이 인터페이스를 구현하여 교체
 */
interface ChatRepository {
    /**
     * 메시지를 전송하고 응답을 받음
     * 
     * @param message 전송할 메시지
     * @return 상대방의 응답 메시지
     */
    suspend fun sendMessage(message: String): Result<ChatMessage>
    
    /**
     * 대화 상태를 초기화
     */
    suspend fun resetConversation()
}

