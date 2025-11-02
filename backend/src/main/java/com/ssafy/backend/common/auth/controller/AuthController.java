package com.ssafy.backend.common.auth.controller;

import com.ssafy.backend.common.auth.dto.request.SocialLoginRequest;
import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "인증 API", description = "소셜 로그인, 로그아웃, 토큰 재발급 API")
@RestController
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "소셜 로그인", description = "외부 제공업체의 액세스 토큰을 이용해 로그인 또는 회원가입을 처리하고 서비스 전용 JWT를 발급합니다.")
    @PostMapping("/login/oauth2/authorization/kakao")
    public ResponseEntity<LoginResponse> socialLogin(@RequestBody SocialLoginRequest request) {
        try {
            LoginResponse response = authService.socialLogin(request);
            return ResponseEntity.ok(response);
        } catch (IllegalArgumentException e) {
            // 401 Unauthorized: 인증 실패 (유효하지 않은 토큰, 이메일 없음 등)
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .build();
        } catch (Exception e) {
            // 500 Internal Server Error: 서버 오류
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .build();
        }
    }

    @Operation(summary = "토큰 재발급", description = "Refresh Token으로 새로운 Access/Refresh 토큰을 발급합니다.")
    @PostMapping("/api/v1/auth/reissue")
    public ResponseEntity<LoginResponse> reissue(@RequestHeader("Authorization-Refresh") String refreshToken) {
        // "Authorization-Refresh" 헤더 사용을 권장
        String cleanToken = refreshToken.replace("Bearer ", "");
        LoginResponse newTokens = authService.reissueToken(cleanToken);
        return ResponseEntity.ok(newTokens);
    }

    @Operation(summary = "로그아웃", description = "서버에서 Refresh Token을 삭제하고 Access Token을 블랙리스트 처리합니다.")
    @PostMapping("/api/v1/auth/logout")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String accessToken) {
        String cleanToken = accessToken.replace("Bearer ", "");
        authService.logout(cleanToken);
        return ResponseEntity.ok().build();
    }
}
