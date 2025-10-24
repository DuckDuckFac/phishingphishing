package com.ssafy.backend.global.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 예외 메시지 우선순위: ex.getMessage() -> ec.getDefaultMessage()
    private String getErrorMessage(Exception ex, ErrorCode ec) {
        return ex.getMessage() != null && !ex.getMessage().isEmpty() 
            ? ex.getMessage() 
            : ec.getDefaultMessage();
    }


    // 비즈니스 예외(우리 도메인 로직에서 정의한 규칙 위반 - ErrorCode 이용)
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
        ErrorCode ec = ex.getErrorCode();
        return ResponseEntity
                .status(ec.getHttpStatus())
                .body(ErrorResponse.of(ec.getHttpStatus().value(), ec.getCode(), getErrorMessage(ex, ec)));
    }

    // spring validation(스프링 검증 예외)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, Object> details = new LinkedHashMap<>();
        for (FieldError fe : ex.getBindingResult().getFieldErrors()) {
            details.put(fe.getField(), fe.getDefaultMessage());
        }
        ErrorCode ec = ErrorCode.INVALID_ARGUMENT;
        return ResponseEntity
                .status(ec.getHttpStatus())
                .body(ErrorResponse.of(ec.getHttpStatus().value(), ec.getCode(), getErrorMessage(ex, ec), details));
    }

    // 필수 파라미터 누락
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParam(MissingServletRequestParameterException ex) {
        ErrorCode ec = ErrorCode.INVALID_ARGUMENT;
        Map<String, Object> details = Map.of("parameter", ex.getParameterName());
        return ResponseEntity
                .status(ec.getHttpStatus())
                .body(ErrorResponse.of(ec.getHttpStatus().value(), ec.getCode(), getErrorMessage(ex, ec), details));
    }


    // 기타 미처리 예외
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        log.error("예상치 못한 오류 발생", ex);
        ErrorCode ec = ErrorCode.INTERNAL_SERVER_ERROR;
        return ResponseEntity
                .status(ec.getHttpStatus())
                .body(ErrorResponse.of(ec.getHttpStatus().value(), ec.getCode(), getErrorMessage(ex, ec)));
    }
}
 