package com.ssafy.backend.domain.chat.controller;

import com.ssafy.backend.common.auth.CustomUserDetails;
import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
import com.ssafy.backend.domain.chat.service.ChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/chat")
public class ChatController {

    private final ChatService chatService;

    @PostMapping
    public ResponseEntity<ChatResponseDto> chat(
            @AuthenticationPrincipal CustomUserDetails customUserDetails,
            @RequestBody ChatRequestDto request) {

        log.info("채팅 호출에 성공하였습니다.");
        String userId = customUserDetails.getEmail();

        ChatResponseDto response = chatService.getChatResponse(userId, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/history")
    public ResponseEntity<String> clearChatHistory(
            @AuthenticationPrincipal CustomUserDetails customUserDetails) {
        String userId = customUserDetails.getEmail();
        chatService.clearChatHistory(userId);
        return ResponseEntity.ok("대화 기록이 성공적으로 삭제되었습니다.");
    }
}
