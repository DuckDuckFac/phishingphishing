package com.ssafy.backend.domain.simulation.dto.response;

/**
 * 시나리오 아이템 DTO
 */
public record ScenarioItemDto(
        String id,
        String title,
        String summary,
        String version
) {
}

