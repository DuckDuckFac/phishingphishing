package com.ssafy.backend.domain.simulation.service;

import com.ssafy.backend.domain.simulation.dto.request.MessageRequestDto;
import com.ssafy.backend.domain.simulation.dto.request.StartRequestDto;
import com.ssafy.backend.domain.simulation.dto.response.*;

import java.util.List;

/**
 * 시뮬레이션 기능의 명세를 정의하는 인터페이스
 */
public interface SimulationService {

    /**
     * 사용 가능한 시나리오 목록을 조회합니다.
     *
     * @return 시나리오 목록
     */
    List<ScenarioItemDto> getScenarios();

    /**
     * 새로운 시뮬레이션 세션을 시작합니다.
     *
     * @param request 시뮬레이션 시작 요청 DTO
     * @return 시뮬레이션 시작 응답 DTO
     */
    StartResponseDto startSimulation(StartRequestDto request);

    /**
     * 시뮬레이션 메시지를 처리하고 응답을 반환합니다.
     *
     * @param request 메시지 요청 DTO
     * @return 메시지 응답 DTO
     */
    MessageResponseDto processMessage(MessageRequestDto request);

    /**
     * 세션의 대화 히스토리를 조회합니다.
     *
     * @param sessionId 세션 ID
     * @return 히스토리 응답 DTO
     */
    HistoryResponseDto getHistory(String sessionId);

    /**
     * 세션의 최종 리포트를 조회합니다.
     *
     * @param sessionId 세션 ID
     * @return 리포트 응답 DTO
     */
    ReportResponseDto getReport(String sessionId);
}

