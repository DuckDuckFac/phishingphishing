package com.ssafy.backend.common.auth.oauth2;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.utils.JwtUtil;
import com.ssafy.backend.common.auth.CustomUserDetails;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class CustomSuccessHandler implements AuthenticationSuccessHandler {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;
    private final ObjectMapper objectMapper; // JSON 변환을 위해 필요

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {

        log.info("소셜 로그인 성공! JWT 발급을 시작합니다.");

        // 1. 인증 객체에서 CustomUserDetails 추출
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        // 2. JWT 토큰 생성
        String accessToken = jwtUtil.createAccessToken(authentication);
        String refreshToken = jwtUtil.createRefreshToken(authentication);

        // 3. Redis에 Refresh Token 저장 (만료 시간 설정)
        redisTemplate.opsForValue().set(
                "RT:" + userDetails.getEmail(), // key는 "RT:사용자이메일" 형식
                refreshToken,
                jwtUtil.getRefreshTokenExpirationMs(),
                TimeUnit.MILLISECONDS
        );

        // 4. 클라이언트에게 전달할 응답 객체 생성
        LoginResponse loginResponse = new LoginResponse(accessToken, refreshToken);

        // 5. 응답 설정: HTTP 상태, Content-Type, 그리고 Body에 JSON 데이터 작성
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(loginResponse));

        log.info("JWT 발급 및 응답 완료. Access Token: {}", accessToken);
    }
}
