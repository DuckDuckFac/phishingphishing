package com.ssafy.backend.domain.simulation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * 시뮬레이션 히스토리 응답 DTO
 */
public record HistoryResponseDto(
        @JsonProperty("session_id")
        String sessionId,
        
        @JsonProperty("scenario_id")
        String scenarioId,
        
        Boolean ended,
        
        List<Map<String, Object>> turns,
        
        String version  // null 가능 (선택적)
) {
}