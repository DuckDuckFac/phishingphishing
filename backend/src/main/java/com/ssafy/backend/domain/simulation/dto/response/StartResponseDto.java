package com.ssafy.backend.domain.simulation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import java.util.List;

/**
 * 시뮬레이션 시작 응답 DTO
 */
public record StartResponseDto(
        @JsonProperty("session_id")
        String sessionId,
        
        @JsonProperty("scenario_id")
        String scenarioId,
        
        @JsonProperty("user_profile")
        Map<String, Object> userProfile,
        
        @JsonProperty("opening_lines")
        String openingLines,
        
        List<String> tags
) {
}

