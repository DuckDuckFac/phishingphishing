package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.entity.User;
import com.ssafy.backend.common.auth.repository.UserRepository;
import com.ssafy.backend.common.auth.utils.JwtUtil;
import com.ssafy.backend.common.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;
    private final UserRepository userRepository; // UserRepository 의존성 주입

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

        // 2. Refresh Token에서 사용자 이메일 추출 (핵심 변경!)
        String userEmail = jwtUtil.getEmailFromToken(refreshToken);
        if (userEmail == null) {
            throw new IllegalArgumentException("Refresh Token에서 사용자 정보를 찾을 수 없습니다.");
        }

        // 3. Redis에 저장된 Refresh Token과 일치하는지 확인
        String redisRefreshToken = redisTemplate.opsForValue().get("RT:" + userEmail);
        if (redisRefreshToken == null || !redisRefreshToken.equals(refreshToken)) {
            // Redis에 없거나, 요청된 토큰과 일치하지 않으면 재로그인 유도
            throw new IllegalArgumentException("토큰 정보가 일치하지 않습니다. 다시 로그인해주세요.");
        }

        // 4. DB에서 사용자 정보를 조회하여 완전한 Authentication 객체 생성
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UsernameNotFoundException("해당 이메일을 가진 사용자를 찾을 수 없습니다: " + userEmail));

        // CustomUserDetails 생성 (권한 정보 포함)
        CustomUserDetails userDetails = new CustomUserDetails(
                user.getId(),
                user.getUuid(),
                user.getName(),
                user.getEmail(),
                // 실제 User 엔티티의 권한 필드를 사용해야 합니다. (예: user.getRole())
                // 여기서는 임시로 "ROLE_USER"를 부여합니다.
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );

        Authentication authentication = new UsernamePasswordAuthenticationToken(userDetails, "", userDetails.getAuthorities());

        // 5. 새로운 Access/Refresh 토큰 생성
        String newAccessToken = jwtUtil.createAccessToken(authentication);
        String newRefreshToken = jwtUtil.createRefreshToken(authentication);

        // 6. Redis에 새로운 Refresh Token 저장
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
