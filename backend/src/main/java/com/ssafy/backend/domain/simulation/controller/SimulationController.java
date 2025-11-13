package com.ssafy.backend.domain.simulation.controller;

import com.ssafy.backend.domain.simulation.dto.request.MessageRequestDto;
import com.ssafy.backend.domain.simulation.dto.request.StartRequestDto;
import com.ssafy.backend.domain.simulation.dto.response.*;
import com.ssafy.backend.domain.simulation.service.SimulationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/simulation")
@Tag(name = "시뮬레이션 API", description = "피싱 시뮬레이션 관련 API")
@SecurityRequirement(name = "bearerAuth")
public class SimulationController {

    private final SimulationService simulationService;

    @GetMapping("/scenarios")
    @Operation(
            summary = "시나리오 목록 조회",
            description = "사용 가능한 피싱 시뮬레이션 시나리오 목록을 조회합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "시나리오 목록 조회 성공",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ScenarioResponseDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "서버 오류 - Python API 연동 실패"
            )
    })
    public ResponseEntity<ScenarioResponseDto> getScenarios() {
        log.info("시나리오 목록 조회 요청");
        List<ScenarioItemDto> scenarios = simulationService.getScenarios();
        return ResponseEntity.ok(new ScenarioResponseDto(scenarios));
    }

    @PostMapping("/start")
    @Operation(
            summary = "시뮬레이션 시작",
            description = "새로운 피싱 시뮬레이션 세션을 생성하고 초기화합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "시뮬레이션 시작 성공",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = StartResponseDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "잘못된 요청 - 시나리오 ID가 없거나 형식이 올바르지 않음"
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "시나리오를 찾을 수 없음"
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "서버 오류 - Python API 연동 실패"
            )
    })
    public ResponseEntity<StartResponseDto> startSimulation(
            @RequestBody
            @Valid
            @Parameter(
                    description = "시뮬레이션 시작 요청 본문",
                    required = true
            )
            StartRequestDto request) {
        log.info("시뮬레이션 시작 요청: scenarioId={}", request.scenarioId());
        StartResponseDto response = simulationService.startSimulation(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/message")
    @Operation(
            summary = "시뮬레이션 메시지 전송",
            description = "시뮬레이션 세션에서 사용자 메시지를 전송하고 AI 응답을 받습니다."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "메시지 처리 성공",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = MessageResponseDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "잘못된 요청 - 메시지가 비어있거나 형식이 올바르지 않음"
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "세션을 찾을 수 없음"
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "서버 오류 - Python API 연동 실패"
            )
    })
    public ResponseEntity<MessageResponseDto> sendMessage(
            @RequestBody
            @Valid
            @Parameter(
                    description = "메시지 요청 본문",
                    required = true
            )
            MessageRequestDto request) {
        log.info("메시지 전송 요청: sessionId={}", request.sessionId());
        MessageResponseDto response = simulationService.processMessage(request);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/history/{sessionId}")
    @Operation(
            summary = "시뮬레이션 히스토리 조회",
            description = "특정 세션의 대화 히스토리를 조회합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "히스토리 조회 성공",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = HistoryResponseDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "세션을 찾을 수 없음"
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "서버 오류 - Python API 연동 실패"
            )
    })
    public ResponseEntity<HistoryResponseDto> getHistory(
            @PathVariable
            @Parameter(
                    description = "세션 ID",
                    required = true
            )
            String sessionId) {
        log.info("히스토리 조회 요청: sessionId={}", sessionId);
        HistoryResponseDto response = simulationService.getHistory(sessionId);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/report/{sessionId}")
    @Operation(
            summary = "시뮬레이션 리포트 조회",
            description = "특정 세션의 최종 리포트를 조회합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(
                    responseCode = "200",
                    description = "리포트 조회 성공",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = ReportResponseDto.class)
                    )
            ),
            @ApiResponse(
                    responseCode = "404",
                    description = "세션을 찾을 수 없음"
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "서버 오류 - Python API 연동 실패"
            )
    })
    public ResponseEntity<ReportResponseDto> getReport(
            @PathVariable
            @Parameter(
                    description = "세션 ID",
                    required = true
            )
            String sessionId) {
        log.info("리포트 조회 요청: sessionId={}", sessionId);
        ReportResponseDto response = simulationService.getReport(sessionId);
        return ResponseEntity.ok(response);
    }
}

