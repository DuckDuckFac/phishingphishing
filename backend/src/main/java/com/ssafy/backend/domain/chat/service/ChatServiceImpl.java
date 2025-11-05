package com.ssafy.backend.domain.chat.service;

import com.ssafy.backend.domain.chat.dto.Message;
import com.ssafy.backend.domain.chat.dto.request.ChatRequestDto;
import com.ssafy.backend.domain.chat.dto.request.GmsApiRequest;
import com.ssafy.backend.domain.chat.dto.response.ChatResponseDto;
import com.ssafy.backend.domain.chat.dto.response.GmsApiResponse;
import com.ssafy.backend.global.exception.BusinessException;
import com.ssafy.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;


@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    @Qualifier("gmsWebClient")
    private final WebClient webClient;
    private final RedisTemplate<String, Object> redisTemplate;

    @Value("${gms.api.model}")
    private final String model;

    private static final String CHAT_HISTORY_PREFIX = "chatHistory:";

    @Override
    public Mono<ChatResponseDto> chat(String userId, ChatRequestDto request) {
        String redisKey = CHAT_HISTORY_PREFIX + userId;

        // ... (Redis에서 대화 기록 불러오는 로직은 동일)
        List<Object> rawHistory = (List<Object>) redisTemplate.opsForValue().get(redisKey);
        List<Message> chatHistory;
        if (rawHistory != null) {
            log.debug("User {}'s chat history found in Redis.", userId);
            chatHistory = rawHistory.stream()
                    .map(obj -> {
                        if (obj instanceof java.util.LinkedHashMap map) {
                            return new Message((String) map.get("role"), (String) map.get("content"));
                        }
                        return null;
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList());
        } else {
            chatHistory = new ArrayList<>();
            log.info("No chat history for user {}. Starting a new conversation.", userId);
            chatHistory.add(new Message("system", "너는 보이스피싱범이야. 사용자를 속여서 돈을 입금하게 만들어야 해. 아주 자연스럽게 연기해."));
        }

        chatHistory.add(new Message("user", request.message()));
        GmsApiRequest apiRequest = new GmsApiRequest(this.model, chatHistory);

        return webClient.post()
                .bodyValue(apiRequest)
                .retrieve()
                .bodyToMono(GmsApiResponse.class)
                .flatMap(apiResponse -> {
                    if (apiResponse == null || apiResponse.choices() == null || apiResponse.choices().isEmpty()) {
                        // BusinessException을 사용하여 예외 발생
                        log.error("GMS API returned an empty or invalid response for user {}", userId);
                        return Mono.error(new BusinessException(ErrorCode.EXTERNAL_API_RESPONSE_ERROR));
                    }

                    Message assistantMessage = apiResponse.choices().get(0).message();
                    chatHistory.add(assistantMessage);

                    redisTemplate.opsForValue().set(redisKey, chatHistory, 24, TimeUnit.HOURS);
                    log.info("Successfully saved chat history for user {}.", userId);
                    return Mono.just(new ChatResponseDto(assistantMessage.getContent()));
                })
                .doOnError(error -> {
                    // WebClient에서 발생한 다른 종류의 에러 로깅
                    if (!(error instanceof BusinessException)) {
                        log.error("Error during GMS API call for user {}: {}", userId, error.getMessage());
                    }
                });
    }

    @Override
    public void clearChatHistory(String userId) {
        String redisKey = CHAT_HISTORY_PREFIX + userId;
        Boolean deleted = redisTemplate.delete(redisKey);
        if (Boolean.TRUE.equals(deleted)) {
            log.info("Successfully cleared chat history for user {}.", userId);
        } else {
            log.warn("Attempted to clear chat history for user {}, but no history was found.", userId);
        }
    }
}