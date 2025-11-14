package com.ssafy.backend.domain.simulation.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 시뮬레이션 메시지 전송 요청 DTO
 */
public record MessageRequestDto(
        @NotBlank(message = "세션 ID는 필수입니다.")
        String sessionId,

        @NotBlank(message = "사용자 메시지는 필수입니다.")
        String userText,

        String checkpointId,

        String choiceId
) {
}

