package com.ssafy.backend.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    // === 인증/권한 관련 ===
    AUTH_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "AUTH_UNAUTHORIZED", "인증이 필요합니다."),
    AUTH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_EXPIRED", "토큰이 만료되었습니다."),
    AUTH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "AUTH_TOKEN_INVALID", "유효하지 않은 토큰입니다."),
    AUTH_REFRESH_TOKEN_NOT_FOUND(HttpStatus.UNAUTHORIZED, "AUTH_REFRESH_TOKEN_NOT_FOUND", "리프레시 토큰을 찾을 수 없습니다."),

    // === 권한 관련 ===
    FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "접근 권한이 없습니다."),
    
    // === 사용자 관련 ===
    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다."),
    USER_ALREADY_EXISTS(HttpStatus.CONFLICT, "USER_ALREADY_EXISTS", "이미 존재하는 사용자입니다."),
    
    // === 데이터 검증 관련 ===
    INVALID_ARGUMENT(HttpStatus.BAD_REQUEST, "INVALID_ARGUMENT", "요청 파라미터가 올바르지 않습니다."),
    VALIDATION_EMAIL_FORMAT(HttpStatus.BAD_REQUEST, "VALIDATION_EMAIL_FORMAT", "이메일 형식이 올바르지 않습니다."),
    VALIDATION_DATE_FORMAT(HttpStatus.BAD_REQUEST, "VALIDATION_DATE_FORMAT", "날짜 형식이 올바르지 않습니다."),
    VALIDATION_REQUIRED_FIELD(HttpStatus.BAD_REQUEST, "VALIDATION_REQUIRED_FIELD", "필수 필드가 누락되었습니다."),
    VALIDATION_OUT_OF_RANGE(HttpStatus.BAD_REQUEST, "VALIDATION_OUT_OF_RANGE", "값이 허용 범위를 벗어났습니다."),

    // === 외부 서비스 관련 ===
    EXTERNAL_SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "EXTERNAL_SERVICE_UNAVAILABLE", "외부 서비스를 사용할 수 없습니다."),
    EXTERNAL_API_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "EXTERNAL_API_TIMEOUT", "외부 API 호출 시간이 초과되었습니다."),
    EXTERNAL_API_RESPONSE_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "EXTERNAL_API_RESPONSE_ERROR", "외부 API로부터 유효한 응답을 받지 못했습니다."),

    // === 리소스 관련 ===
    RESOURCE_CONFLICT(HttpStatus.CONFLICT, "RESOURCE_CONFLICT", "리소스 충돌이 발생했습니다."),
    RESOURCE_LOCKED(HttpStatus.LOCKED, "RESOURCE_LOCKED", "리소스가 잠겨있습니다."),
    RESOURCE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "RESOURCE_TOO_LARGE", "요청 데이터가 너무 큽니다."),
    RESOURCE_DELETE_CONSTRAINT(HttpStatus.CONFLICT, "RESOURCE_DELETE_CONSTRAINT", "관련된 데이터가 있어서 삭제할 수 없습니다."),
    
    // === 시스템 오류 ===
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "예상치 못한 오류가 발생했습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String defaultMessage;

    ErrorCode(HttpStatus httpStatus, String code, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
