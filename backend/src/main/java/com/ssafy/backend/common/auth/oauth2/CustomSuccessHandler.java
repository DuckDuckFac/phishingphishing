package com.ssafy.backend.common.auth.oauth2;

import com.ssafy.backend.common.auth.CustomUserDetails;
import com.ssafy.backend.common.auth.utils.JwtUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class CustomSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${mobile.redirect-uri}")
    private String mobileRedirectUri;

    @Value("${backend.base-url}")
    private String backendBaseUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {

        log.info("소셜 로그인 성공! JWT 발급을 시작합니다.");

        // 1. 인증 객체에서 CustomUserDetails 추출
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        // 2. JWT 토큰 생성
        String accessToken = jwtUtil.createAccessToken(authentication);
        String refreshToken = jwtUtil.createRefreshToken(authentication);

        // 3. Redis에 Refresh Token 저장 (만료 시간 설정)
        redisTemplate.opsForValue().set(
                "RT:" + userDetails.getEmail(),
                refreshToken,
                jwtUtil.getRefreshTokenExpirationMs(),
                TimeUnit.MILLISECONDS
        );

        log.info("JWT 발급 완료. Access Token: {}", accessToken);

        // 4. 모바일/웹 요청 구분 및 리다이렉트
        String redirectUrl = determineRedirectUrl(request, accessToken, refreshToken);
        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }

    /**
     * User-Agent를 통해 모바일/웹 요청을 구분합니다.
     * 모바일 요청: 커스텀 URL 스킴으로 리다이렉트하여 앱에서 토큰을 수신
     * 웹 요청: BACKEND_BASE_URL로 설정된 도메인의 콜백 엔드포인트로 리다이렉트
     */
    private String determineRedirectUrl(HttpServletRequest request, String accessToken, String refreshToken) {
        String userAgent = request.getHeader("User-Agent");

        boolean isMobileApp = userAgent != null &&
                (userAgent.contains("Android") || userAgent.contains("iPhone") ||
                        userAgent.contains("iPad") || userAgent.contains("Mobile"));

        if (isMobileApp) {
            log.info("모바일 앱 요청으로 인식됨: {}", userAgent);
            return String.format("%s?accessToken=%s&refreshToken=%s",
                    mobileRedirectUri, accessToken, refreshToken);
        } else {
            log.info("웹 요청으로 인식됨");
            return String.format("%s/api/v1/auth/callback?accessToken=%s&refreshToken=%s",
                    backendBaseUrl, accessToken, refreshToken);
        }
    }
}
