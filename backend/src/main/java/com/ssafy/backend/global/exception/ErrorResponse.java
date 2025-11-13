package com.ssafy.backend.global.exception;

// import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;

@Getter
// @Schema(description = "에러 API 응답")
public class ErrorResponse {

    // @Schema(description = "HTTP 상태 코드")
    private final int status;

    // @Schema(description = "비즈니스 에러 코드")
    private final String code;

    // @Schema(description = "에러 메시지")
    private final String message;

    // @Schema(description = "발생 시각")
    private final LocalDateTime timestamp;

    // @Schema(description = "추가 상세(검증 오류 등)")
    private final Map<String, Object> details;

    private ErrorResponse(int status, String code, String message, Map<String, Object> details) {
        this.status = status;
        this.code = code;
        this.message = message;
        this.timestamp = LocalDateTime.now();
        this.details = details;
    }

    public static ErrorResponse of(int status, String code, String message) {
        return new ErrorResponse(status, code, message, null);
    }

    public static ErrorResponse of(int status, String code, String message, Map<String, Object> details) {
        return new ErrorResponse(status, code, message, details);
    }
}
