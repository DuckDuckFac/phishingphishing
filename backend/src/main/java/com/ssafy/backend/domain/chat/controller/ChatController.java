package com.ssafy.backend.domain.chat.controller;

import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
import com.ssafy.backend.domain.chat.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

/**
 * 챗봇 관련 API 요청을 처리하는 컨트롤러
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    /**
     * 사용자의 메시지를 받아 챗봇과 대화를 진행합니다.
     *
     * @param userDetails 현재 로그인한 사용자 정보
     * @param request 사용자가 보낸 메시지 DTO
     * @return AI 모델의 응답 Mono
     */
    @PostMapping
    public Mono<ResponseEntity<ChatResponseDto>> chat(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody ChatRequestDto request) {

        String userId = userDetails.getUsername();

        return chatService.chat(userId, request)
                .map(ResponseEntity::ok);
    }

    /**
     * 현재 사용자의 대화 기록을 모두 삭제합니다.
     *
     * @param userDetails 현재 로그인한 사용자 정보
     * @return 성공 메시지
     */
    @DeleteMapping("/history")
    public ResponseEntity<String> clearChatHistory(@AuthenticationPrincipal UserDetails userDetails) {
        String userId = userDetails.getUsername();
        chatService.clearChatHistory(userId);
        return ResponseEntity.ok("대화 기록이 성공적으로 삭제되었습니다.");
    }
}
