package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.utils.JwtUtil;
import com.ssafy.backend.common.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;

    @Override
    public void logout(String accessToken) {
        // 1. 토큰 유효성 검증
        if (!jwtUtil.validateToken(accessToken)) {
            throw new IllegalArgumentException("유효하지 않은 토큰입니다.");
        }

        // 2. 토큰에서 인증 정보 추출
        Authentication authentication = jwtUtil.getAuthentication(accessToken);
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userEmail = userDetails.getEmail();

        // 3. Redis에서 해당 유저의 Refresh Token 삭제
        if (redisTemplate.opsForValue().get("RT:" + userEmail) != null) {
            redisTemplate.delete("RT:" + userEmail);
            log.info("Redis에서 Refresh Token을 삭제했습니다. User: {}", userEmail);
        }

        // 4. 현재 Access Token을 블랙리스트에 추가 (남은 유효시간 동안)
        Long expiration = jwtUtil.getExpiration(accessToken);
        redisTemplate.opsForValue().set("blacklist:" + accessToken, "logout", expiration, TimeUnit.MILLISECONDS);
        log.info("Access Token을 블랙리스트에 추가했습니다. User: {}", userEmail);
    }

    @Override
    public LoginResponse reissueToken(String refreshToken) {
        // 1. Refresh Token 유효성 검증
        if (!jwtUtil.validateToken(refreshToken)) {
            throw new IllegalArgumentException("유효하지 않은 Refresh Token 입니다.");
        }

        // 2. Refresh Token에서 인증 정보 추출
        Authentication authentication = jwtUtil.getAuthentication(refreshToken);
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
        String userEmail = userDetails.getEmail();

        // 3. Redis에 저장된 Refresh Token과 일치하는지 확인
        String redisRefreshToken = redisTemplate.opsForValue().get("RT:" + userEmail);
        if (!refreshToken.equals(redisRefreshToken)) {
            // 이 경우는 다른 곳에서 이미 재발급을 받았거나, 탈취 가능성을 의미할 수 있습니다.
            throw new IllegalArgumentException("토큰 정보가 일치하지 않습니다. 다시 로그인해주세요.");
        }

        // 4. 새로운 Access/Refresh 토큰 생성
        String newAccessToken = jwtUtil.createAccessToken(authentication);
        String newRefreshToken = jwtUtil.createRefreshToken(authentication);

        // 5. Redis에 새로운 Refresh Token 저장 (기존 것 덮어쓰기)
        redisTemplate.opsForValue().set(
                "RT:" + userEmail,
                newRefreshToken,
                jwtUtil.getRefreshTokenExpirationMs(),
                TimeUnit.MILLISECONDS
        );

        log.info("토큰 재발급 완료. User: {}", userEmail);

        return new LoginResponse(newAccessToken, newRefreshToken);
    }
}
