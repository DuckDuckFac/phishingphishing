package com.ssafy.backend.domain.simulation.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * 시뮬레이션 메시지 응답 DTO
 */
public record MessageResponseDto(
        String content,
        String event,  // null 가능 (정상 응답 시 없음, "END_SIMULATION" 또는 null)
        Map<String, Object> report,  // null 가능 (정상 응답 시 없음)
        
        @JsonProperty("phase_index")
        Integer phaseIndex,
        
        @JsonProperty("step_index")
        Integer stepIndex,
        
        String result,  // null 가능 ("TRAPPED", "SAFE_EXIT" 또는 null)
        
        Map<String, Object> checkpoint,  // null 가능 (체크포인트 발동 시)
        
        @JsonProperty("input_locked")
        Boolean inputLocked,  // null 가능 (체크포인트 발동 시)
        
        @JsonProperty("checkpoint_choice")
        Map<String, Object> checkpointChoice,  // null 가능 (체크포인트 선택 시)
        
        @JsonProperty("trap_stage")
        Integer trapStage,  // null 가능 (선택적)
        
        @JsonProperty("turns_in_current_phase")
        Integer turnsInCurrentPhase  // null 가능 (선택적)
) {
}

