//package com.ssafy.backend.domain.chat.controller;
//
//import com.ssafy.backend.common.auth.CustomUserDetails;
//import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
//import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
//import com.ssafy.backend.domain.chat.service.ChatService;
//import io.swagger.v3.oas.annotations.Operation;
//import io.swagger.v3.oas.annotations.Parameter;
//import io.swagger.v3.oas.annotations.media.Content;
//import io.swagger.v3.oas.annotations.media.Schema;
//import io.swagger.v3.oas.annotations.responses.ApiResponse;
//import io.swagger.v3.oas.annotations.responses.ApiResponses;
//import io.swagger.v3.oas.annotations.security.SecurityRequirement;
//import io.swagger.v3.oas.annotations.tags.Tag;
//import lombok.RequiredArgsConstructor;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.http.ResponseEntity;
//import org.springframework.security.core.annotation.AuthenticationPrincipal;
//import org.springframework.web.bind.annotation.*;
//
//@Slf4j
//@RestController
//@RequiredArgsConstructor
//@RequestMapping("/api/v1/chat")
//@Tag(name = "챗봇 API", description = "보이스피싱 체험 챗봇 관련 API")
//@SecurityRequirement(name = "bearerAuth")
//public class ChatController {
//
//    private final ChatService chatService;
//
//    @PostMapping
//    @Operation(
//            summary = "챗봇과 대화",
//            description = "사용자가 입력한 메시지를 LLM에 전달하여 보이스피싱 시뮬레이션 응답을 받습니다. " +
//                    "Redis를 통해 사용자별 대화 내용이 저장되어 문맥이 유지됩니다."
//    )
//    @ApiResponses(value = {
//            @ApiResponse(
//                    responseCode = "200",
//                    description = "챗봇 응답 성공",
//                    content = @Content(
//                            mediaType = "application/json",
//                            schema = @Schema(
//                                    description = "챗봇의 응답 데이터",
//                                    example = "{\n  \"response\": \"네, 맞습니다.\",\n  \"timestamp\": \"2025-11-05T15:40:00Z\",\n  \"turnCount\": 3\n}"
//                            )
//                    )
//            ),
//            @ApiResponse(
//                    responseCode = "400",
//                    description = "잘못된 요청 - 메시지가 비어있거나 형식이 올바르지 않음"
//            ),
//            @ApiResponse(
//                    responseCode = "401",
//                    description = "인증 실패 - JWT 토큰이 없거나 유효하지 않음"
//            ),
//            @ApiResponse(
//                    responseCode = "500",
//                    description = "서버 오류 - LLM API 연동 실패 또는 Redis 오류"
//            )
//    })
//    public ResponseEntity<ChatResponseDto> chat(
//            @AuthenticationPrincipal
//            @Parameter(
//                    description = "인증된 사용자 정보 (JWT 토큰에서 자동 추출)",
//                    required = true
//            )
//            CustomUserDetails customUserDetails,
//            @RequestBody
//            @Parameter(
//                    description = "사용자의 채팅 메시지",
//                    required = true,
//                    schema = @Schema(
//                            description = "메시지 요청 본문",
//                            example = "{\n  \"message\": \"안녕하세요\"\n}"
//                    )
//            )
//            ChatRequestDto request) {
//
//        log.info("채팅 호출에 성공하였습니다. userId: {}", customUserDetails.getEmail());
//        String userId = customUserDetails.getEmail();
//
//        ChatResponseDto response = chatService.getChatResponse(userId, request);
//        return ResponseEntity.ok(response);
//    }
//
//    @DeleteMapping("/history")
//    @Operation(
//            summary = "대화 기록 삭제",
//            description = "현재 사용자의 모든 채팅 대화 기록을 Redis에서 삭제합니다. " +
//                    "이후 새로운 대화는 이전 문맥 없이 처음부터 시작됩니다."
//    )
//    @ApiResponses(value = {
//            @ApiResponse(
//                    responseCode = "200",
//                    description = "대화 기록 삭제 성공",
//                    content = @Content(
//                            mediaType = "text/plain",
//                            schema = @Schema(
//                                    type = "string",
//                                    example = "대화 기록이 성공적으로 삭제되었습니다."
//                            )
//                    )
//            ),
//            @ApiResponse(
//                    responseCode = "401",
//                    description = "인증 실패 - JWT 토큰이 없거나 유효하지 않음"
//            ),
//            @ApiResponse(
//                    responseCode = "500",
//                    description = "서버 오류 - Redis 삭제 실패"
//            )
//    })
//    public ResponseEntity<String> clearChatHistory(
//            @AuthenticationPrincipal
//            @Parameter(
//                    description = "인증된 사용자 정보 (JWT 토큰에서 자동 추출)",
//                    required = true
//            )
//            CustomUserDetails customUserDetails) {
//
//        String userId = customUserDetails.getEmail();
//        log.info("대화 기록 삭제 요청. userId: {}", userId);
//
//        chatService.clearChatHistory(userId);
//
//        log.info("대화 기록이 삭제되었습니다. userId: {}", userId);
//        return ResponseEntity.ok("대화 기록이 성공적으로 삭제되었습니다.");
//    }
//}
