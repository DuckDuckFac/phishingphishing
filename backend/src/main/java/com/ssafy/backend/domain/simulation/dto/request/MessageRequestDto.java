package com.ssafy.backend.domain.simulation.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 시뮬레이션 메시지 전송 요청 DTO
 */
public record MessageRequestDto(
        @NotBlank(message = "세션 ID는 필수입니다.")
        String sessionId,

        // choiceId가 없을 때만 필수 (체크포인트 선택 시에는 빈 문자열 허용)
        String userText,

        String checkpointId,

        String choiceId
) {
    /**
     * 사용자 메시지 검증
     * choiceId가 없을 때만 userText가 필수입니다.
     * Swagger 문서에서 숨김 처리 (검증 메서드이지 요청 필드가 아님)
     */
    @AssertTrue(message = "체크포인트 선택이 아닌 경우 사용자 메시지는 필수입니다.")
    @Schema(hidden = true)
    public boolean validateUserText() {
        // choiceId가 있으면 userText는 선택적 (빈 문자열 허용)
        if (choiceId != null && !choiceId.isBlank()) {
            return true;
        }
        // choiceId가 없으면 userText는 필수
        return userText != null && !userText.isBlank();
    }
}

