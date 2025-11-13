//package com.ssafy.backend.domain.chat.service;
//
//import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
//import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
//
///**
// * 챗봇 기능의 명세를 정의하는 인터페이스
// */
//public interface ChatService {
//
//    /**
//     * 사용자의 메시지를 처리하고 AI 모델과 상호작용하여 응답을 반환합니다.
//     * 대화의 문맥은 사용자별로 Redis에 저장 및 관리됩니다.
//     *
//     * @param userId 현재 사용자의 고유 식별자
//     * @param request 사용자가 입력한 메시지 DTO
//     * @return AI 모델의 응답을 담은 DTO의 Mono 객체
//     */
//    ChatResponseDto getChatResponse(String userId, ChatRequestDto request);
//
//    /**
//     * 특정 사용자의 Redis에 저장된 대화 기록을 삭제합니다.
//     *
//     * @param userId 대화 기록을 삭제할 사용자의 고유 식별자
//     */
//    void clearChatHistory(String userId);
//}