package com.ssafy.backend.domain.simulation.dto.response;

import java.util.List;

/**
 * 시나리오 목록 응답 DTO
 */
public record ScenarioResponseDto(
        List<ScenarioItemDto> items
) {
}

