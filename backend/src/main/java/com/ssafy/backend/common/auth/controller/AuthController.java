package com.ssafy.backend.common.auth.controller;

import com.ssafy.backend.common.auth.dto.request.MobileLoginRequest;
import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "인증 API", description = "소셜 로그인, 로그아웃, 토큰 재발급 API")
@Slf4j
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(
            summary = "토큰 재발급",
            description = "Refresh Token으로 새로운 Access/Refresh 토큰을 발급합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "토큰 재발급 성공",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "401", description = "Refresh Token 만료 또는 불일치")
    })
    @PostMapping("/reissue")
    public ResponseEntity<LoginResponse> reissue(
            @RequestHeader("Authorization-Refresh") String refreshToken) {

        log.info("토큰 재발급 요청");

        try {
            String cleanToken = refreshToken.replace("Bearer ", "");
            LoginResponse newTokens = authService.reissueToken(cleanToken);
            return ResponseEntity.ok(newTokens);
        } catch (Exception e) {
            log.error("토큰 재발급 실패", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    @Operation(
            summary = "로그아웃",
            description = "서버에서 Refresh Token을 삭제하고 Access Token을 블랙리스트 처리합니다."
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "로그아웃 성공"),
            @ApiResponse(responseCode = "401", description = "Access Token 오류")
    })
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader("Authorization") String accessToken) {

        log.info("로그아웃 요청");

        try {
            String cleanToken = accessToken.replace("Bearer ", "");
            authService.logout(cleanToken);
            log.info("로그아웃 성공");
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("로그아웃 실패", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    /**
     * 웹 OAuth2 콜백 엔드포인트
     * 웹에서 OAuth2 인증 완료 후 CustomSuccessHandler가 리다이렉트하는 엔드포인트입니다.
     * 쿼리 파라미터로 전달된 토큰을 검증하고 응답합니다.
     */
    @Operation(
            summary = "웹 OAuth2 콜백",
            description = "웹 환경에서 소셜 로그인 후 토큰을 수신하는 엔드포인트"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "로그인 성공",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "401", description = "토큰 오류")
    })
    @GetMapping("/callback")
    public ResponseEntity<LoginResponse> oauthCallback(
            @RequestParam(name = "accessToken") String accessToken,
            @RequestParam(name = "refreshToken") String refreshToken,
            @RequestParam(name = "error", required = false) String error) {

        if (error != null) {
            log.error("OAuth2 콜백 에러: {}", error);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        log.info("웹 OAuth2 콜백 성공");
        LoginResponse loginResponse = new LoginResponse(accessToken, refreshToken);
        return ResponseEntity.ok(loginResponse);
    }

    /**
     * 모바일 OAuth2 콜백 엔드포인트
     * Android 앱에서 카카오 SDK로 로그인 후 받은 카카오 토큰을 전송받습니다.
     * 카카오 토큰을 검증한 후 JWT 토큰을 발급합니다.
     */
    @Operation(
            summary = "모바일 OAuth2 콜백",
            description = "Android 앱에서 카카오 SDK 로그인 후 토큰을 수신받아 JWT 발급"
    )
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "로그인 성공",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = LoginResponse.class))),
            @ApiResponse(responseCode = "401", description = "토큰 검증 실패")
    })
    @PostMapping("/mobile/callback")
    public ResponseEntity<LoginResponse> mobileCallback(
            @RequestBody MobileLoginRequest request) {

        log.info("모바일 OAuth2 콜백 요청: {}", request.getProvider());

        try {
            LoginResponse loginResponse = authService.validateKakaoTokenAndLogin(
                    request.getKakaoAccessToken(),
                    request.getProvider()
            );

            log.info("모바일 콜백 성공");
            return ResponseEntity.ok(loginResponse);
        } catch (Exception e) {
            log.error("모바일 콜백 실패", e);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }
}
