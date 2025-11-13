//package com.ssafy.backend.domain.chat.service;
//
//import com.fasterxml.jackson.core.type.TypeReference;
//import com.fasterxml.jackson.databind.JsonNode;
//import com.fasterxml.jackson.databind.ObjectMapper;
//import com.ssafy.backend.domain.chat.dto.Message;
//import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
//import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.data.redis.core.RedisTemplate;
//import org.springframework.data.redis.core.ValueOperations;
//import org.springframework.http.HttpEntity;
//import org.springframework.http.HttpHeaders;
//import org.springframework.http.MediaType;
//import org.springframework.stereotype.Service;
//import org.springframework.web.client.RestTemplate;
//
//import java.util.ArrayList;
//import java.util.List;
//import java.util.concurrent.TimeUnit;
//import java.util.stream.Collectors;
//
//@Slf4j
//@Service
//public class ChatServiceImpl implements ChatService {
//
//    private final RestTemplate restTemplate;
//    private final RedisTemplate<String, Object> redisTemplate;
//    private final ObjectMapper objectMapper;
//    private final String apiKey;
//    private final String baseUrl;
//    private final String model;
//
//    private static final String REDIS_CHAT_HISTORY_PREFIX = "chatHistory:";
//
//    private static final String SYSTEM_PROMPT =
//            """
//                너는 보이스피싱범이야. 사용자를 속여서 돈을 입금하게 만들어야 해. 아주 자연스럽게 연기해.
//            """;
//
//
//    public ChatServiceImpl(RestTemplate restTemplate,
//                           RedisTemplate<String, Object> redisTemplate,
//                           @Value("${gms.api.key}") String apiKey,
//                           @Value("${gms.api.url}") String baseUrl,
//                           @Value("${gms.api.model}") String model) {
//        this.restTemplate = restTemplate;
//        this.redisTemplate = redisTemplate;
//        this.objectMapper = new ObjectMapper();
//        this.apiKey = apiKey;
//        this.baseUrl = baseUrl;
//        this.model = model;
//    }
//
//    @Override
//    public ChatResponseDto getChatResponse(String userId, ChatRequestDto request) {
//        String conversationKey = REDIS_CHAT_HISTORY_PREFIX + userId;
//        ValueOperations<String, Object> valueOps = redisTemplate.opsForValue();
//        List<Message> conversationHistory = new ArrayList<>();
//
//        try {
//            // 1. Redis에서 이전 대화 기록 불러오기
//            Object historyObject = valueOps.get(conversationKey);
//
//            if (historyObject != null) {
//                log.debug("User {}'s chat history found in Redis.", userId);
//
//                if (historyObject instanceof List<?>) {
//                    conversationHistory = ((List<?>) historyObject).stream()
//                            .map(obj -> {
//                                if (obj instanceof Message) {
//                                    return (Message) obj;
//                                } else if (obj instanceof java.util.LinkedHashMap) {
//                                    java.util.LinkedHashMap<?, ?> map = (java.util.LinkedHashMap<?, ?>) obj;
//                                    return new Message(
//                                            (String) map.get("role"),
//                                            (String) map.get("content")
//                                    );
//                                }
//                                return null;
//                            })
//                            .filter(java.util.Objects::nonNull)
//                            .collect(Collectors.toList());
//                }
//            }
//
//            // 2. 대화 기록이 없으면 시스템 프롬프트 추가
//            if (conversationHistory.isEmpty()) {
//                log.info("No chat history for user {}. Starting a new conversation.", userId);
//                conversationHistory.add(new Message("system", SYSTEM_PROMPT));
//            }
//
//            // 3. 현재 사용자 메시지 추가
//            conversationHistory.add(new Message("user", request.message()));
//
//            // 4. JSON 요청 본문 생성
//            String messagesJson = conversationHistory.stream()
//                    .map(msg -> {
//                        String escapedContent = msg.getContent()
//                                .replace("\\", "\\\\")
//                                .replace("\"", "\\\"")
//                                .replace("\n", "\\n")
//                                .replace("\r", "\\r");
//                        return String.format("{\"role\": \"%s\", \"content\": \"%s\"}",
//                                msg.getRole(), escapedContent);
//                    })
//                    .collect(Collectors.joining(","));
//
//            String requestJson = String.format(
//                    "{\"model\": \"%s\", \"messages\": [%s]}",
//                    this.model,
//                    messagesJson
//            );
//            // 5. HTTP 헤더 설정
//            HttpHeaders headers = new HttpHeaders();
//            headers.setContentType(MediaType.APPLICATION_JSON);
//            headers.setBearerAuth(apiKey);
//            HttpEntity<String> entity = new HttpEntity<>(requestJson, headers);
//
//            log.info("Sending request to GMS API for user: {}", userId);
//
//            // 6. GMS API 호출
//            String jsonResponse = restTemplate.postForObject(
//                    baseUrl,
//                    entity,
//                    String.class
//            );
//
//            // 7. 응답 파싱
//            if (jsonResponse != null) {
//                JsonNode rootNode = objectMapper.readTree(jsonResponse);
//                String aiAnswer = rootNode.path("choices").get(0).path("message").path("content").asText();
//
//                // 8. AI 응답을 대화 기록에 추가
//                conversationHistory.add(new Message("assistant", aiAnswer));
//
//                // 9. 업데이트된 대화 기록을 Redis에 저장
//                valueOps.set(conversationKey, conversationHistory, 24, TimeUnit.HOURS);
//
//                log.info("Successfully saved chat history for user {}.", userId);
//
//                return new ChatResponseDto(aiAnswer);
//            }
//
//        } catch (Exception e) {
//            log.error("Error during GMS API call for user {}: {}", userId, e.getMessage(), e);
//            return new ChatResponseDto("챗봇 응답 처리 중 오류가 발생했습니다.");
//        }
//
//        return new ChatResponseDto("유효한 응답을 받지 못했습니다.");
//    }
//
//    @Override
//    public void clearChatHistory(String userId) {
//        String conversationKey = REDIS_CHAT_HISTORY_PREFIX + userId;
//        redisTemplate.delete(conversationKey);
//        log.info("Cleared chat history for user: {}", userId);
//    }
//}
