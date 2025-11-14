package com.ssafy.backend.domain.simulation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import java.util.List;

/**
 * 시뮬레이션 리포트 응답 DTO
 */
public record ReportResponseDto(
        @JsonProperty("session_id")
        String sessionId,
        
        @JsonProperty("scenario_id")
        String scenarioId,
        
        String result,
        Integer score,
        String feedback,
        
        @JsonProperty("educational_content")
        Map<String, Object> educationalContent,
        
        List<String> tags
) {
}

