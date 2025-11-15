package com.ssafy.backend.domain.simulation.service;

import com.ssafy.backend.domain.simulation.dto.request.MessageRequestDto;
import com.ssafy.backend.domain.simulation.dto.request.StartRequestDto;
import com.ssafy.backend.domain.simulation.dto.response.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SimulationServiceImpl implements SimulationService {

    private final RestTemplate restTemplate;

    @Value("${simulation.api.base-url}")
    private String simulationApiBaseUrl;

    @Override
    public List<ScenarioItemDto> getScenarios() {
        try {
            String url = simulationApiBaseUrl + "/ai/api/v1/scenarios";
            ResponseEntity<ScenarioResponseDto> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    null,
                    ScenarioResponseDto.class
            );
            return response.getBody() != null ? response.getBody().items() : List.of();
        } catch (RestClientException e) {
            log.error("시나리오 목록 조회 실패", e);
            throw new RuntimeException("시나리오 목록 조회에 실패했습니다: " + e.getMessage(), e);
        }
    }

    @Override
    public StartResponseDto startSimulation(StartRequestDto request) {
        try {
            String url = simulationApiBaseUrl + "/ai/api/v1/start";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, String> requestBody = new HashMap<>();
            requestBody.put("scenario_id", request.scenarioId());

            HttpEntity<Map<String, String>> httpEntity = new HttpEntity<>(requestBody, headers);

            ResponseEntity<StartResponseDto> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    httpEntity,
                    StartResponseDto.class
            );

            return response.getBody();
        } catch (RestClientException e) {
            log.error("시뮬레이션 시작 실패: sessionId={}", request.scenarioId(), e);
            throw new RuntimeException("시뮬레이션 시작에 실패했습니다: " + e.getMessage(), e);
        }
    }

    @Override
    public MessageResponseDto processMessage(MessageRequestDto request) {
        try {
            String url = simulationApiBaseUrl + "/ai/api/v1/message";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> requestBody = new HashMap<>();
            requestBody.put("session_id", request.sessionId());
            // userText가 null이면 빈 문자열로 처리 (체크포인트 선택 시)
            requestBody.put("user_text", request.userText() != null ? request.userText() : "");
            if (request.checkpointId() != null) {
                requestBody.put("checkpoint_id", request.checkpointId());
            }
            if (request.choiceId() != null) {
                requestBody.put("choice_id", request.choiceId());
            }

            HttpEntity<Map<String, Object>> httpEntity = new HttpEntity<>(requestBody, headers);

            ResponseEntity<MessageResponseDto> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    httpEntity,
                    MessageResponseDto.class
            );

            return response.getBody();
        } catch (RestClientException e) {
            log.error("메시지 처리 실패: sessionId={}", request.sessionId(), e);
            throw new RuntimeException("메시지 처리에 실패했습니다: " + e.getMessage(), e);
        }
    }

    @Override
    public HistoryResponseDto getHistory(String sessionId) {
        try {
            String url = simulationApiBaseUrl + "/ai/api/v1/history/" + sessionId;

            ResponseEntity<HistoryResponseDto> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    null,
                    HistoryResponseDto.class
            );

            return response.getBody();
        } catch (RestClientException e) {
            log.error("히스토리 조회 실패: sessionId={}", sessionId, e);
            throw new RuntimeException("히스토리 조회에 실패했습니다: " + e.getMessage(), e);
        }
    }

    @Override
    public ReportResponseDto getReport(String sessionId) {
        try {
            String url = simulationApiBaseUrl + "/ai/api/v1/report/" + sessionId;

            ResponseEntity<ReportResponseDto> response = restTemplate.exchange(
                    url,
                    HttpMethod.GET,
                    null,
                    ReportResponseDto.class
            );

            return response.getBody();
        } catch (RestClientException e) {
            log.error("리포트 조회 실패: sessionId={}", sessionId, e);
            throw new RuntimeException("리포트 조회에 실패했습니다: " + e.getMessage(), e);
        }
    }
}

