package com.ssafy.backend.domain.simulation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * 시뮬레이션 메시지 응답 DTO
 */
public record MessageResponseDto(
        String content,
        String event,  // null 가능 (정상 응답 시 없음)
        Map<String, Object> report,  // null 가능 (정상 응답 시 없음)
        
        @JsonProperty("user_reaction")
        String userReaction,  // null 가능
        
        @JsonProperty("current_state")
        String currentState,
        
        @JsonProperty("next_state")
        String nextState,
        
        Map<String, Object> checkpoint,  // null 가능 (체크포인트 발동 시)
        
        @JsonProperty("input_locked")
        Boolean inputLocked,  // null 가능 (체크포인트 발동 시)
        
        @JsonProperty("checkpoint_choice")
        Map<String, Object> checkpointChoice  // null 가능 (체크포인트 선택 시)
) {
}

