package com.ssafy.backend.common.auth.utils;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        try {
            // 1. Request Header에서 "Bearer " 토큰 추출
            String token = resolveTokenFromHeader(request);

            // 2. 토큰 유효성 검사
            if (StringUtils.hasText(token) && jwtUtil.validateToken(token)) {

                // 3. Redis 블랙리스트에서 로그아웃된 토큰인지 확인
                String isBlacklisted = redisTemplate.opsForValue().get("blacklist:" + token);
                if (ObjectUtils.isEmpty(isBlacklisted)) {

                    // 4. 유효하고 로그아웃되지 않은 토큰이면 인증 정보(Authentication)를 생성하여 SecurityContext에 저장
                    Authentication authentication = jwtUtil.getAuthentication(token);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                    log.debug("Security Context에 '{}' 인증 정보를 저장했습니다, uri: {}", authentication.getName(), request.getRequestURI());

                } else {
                    log.warn("로그아웃 처리된 토큰입니다. uri: {}", request.getRequestURI());
                }
            }
        } catch (Exception e) {
            log.error("JWT 필터 처리 중 예외가 발생했습니다: {}", e.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    /**
     * Request Header에서 "Bearer " 접두사를 제거하고 토큰 정보만 추출하는 메서드
     */
    private String resolveTokenFromHeader(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
