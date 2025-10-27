package com.ssafy.backend.common.auth.controller;

import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.service.AuthService; // 이전에 만든 AuthService
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "인증 API", description = "소셜 로그인, 로그아웃, 토큰 재발급 API")
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "토큰 재발급", description = "Refresh Token으로 새로운 Access/Refresh 토큰을 발급합니다.")
    @PostMapping("/reissue")
    public ResponseEntity<LoginResponse> reissue(@RequestHeader("Authorization-Refresh") String refreshToken) {
        // "Authorization-Refresh" 헤더 사용을 권장
        String cleanToken = refreshToken.replace("Bearer ", "");
        LoginResponse newTokens = authService.reissueToken(cleanToken);
        return ResponseEntity.ok(newTokens);
    }

    @Operation(summary = "로그아웃", description = "서버에서 Refresh Token을 삭제하고 Access Token을 블랙리스트 처리합니다.")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestHeader("Authorization") String accessToken) {
        String cleanToken = accessToken.replace("Bearer ", "");
        authService.logout(cleanToken);
        return ResponseEntity.ok().build();
    }
}
