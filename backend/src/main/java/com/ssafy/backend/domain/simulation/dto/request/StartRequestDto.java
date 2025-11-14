package com.ssafy.backend.domain.simulation.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 시뮬레이션 시작 요청 DTO
 */
public record StartRequestDto(
        @NotBlank(message = "시나리오 ID는 필수입니다.")
        String scenarioId
) {
}

