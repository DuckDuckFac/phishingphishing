package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.dto.request.SocialLoginRequest;
import com.ssafy.backend.common.auth.dto.response.LoginResponse;
import com.ssafy.backend.common.auth.entity.User;
import com.ssafy.backend.common.auth.oauth2.OAuth2UserInfo;
import com.ssafy.backend.common.auth.oauth2.OAuth2UserInfoFactory;
import com.ssafy.backend.common.auth.repository.UserRepository;
import com.ssafy.backend.common.auth.utils.JwtUtil;
import com.ssafy.backend.common.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final JwtUtil jwtUtil;
    private final RedisTemplate<String, String> redisTemplate;
    private final UserRepository userRepository;
    private final RestTemplate restTemplate;

    @Override
    public LoginResponse socialLogin(SocialLoginRequest request) {
        log.info("소셜 로그인 시작. Provider: {}", request.getProvider());
        
        // 1. Provider 검증
        if (!"kakao".equalsIgnoreCase(request.getProvider())) {
            throw new IllegalArgumentException("지원하지 않는 소셜 로그인 제공자입니다: " + request.getProvider());
        }

        // 2. 카카오 API로 사용자 정보 조회 (토큰 검증 포함)
        Map<String, Object> kakaoUserInfo;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("Authorization", "Bearer " + request.getAccessToken());
            HttpEntity<String> entity = new HttpEntity<>(headers);

            ResponseEntity<Map> response = restTemplate.exchange(
                    "https://kapi.kakao.com/v2/user/me",
                    HttpMethod.GET,
                    entity,
                    Map.class
            );

            kakaoUserInfo = response.getBody();
            if (kakaoUserInfo == null) {
                throw new IllegalStateException("카카오 사용자 정보를 받아올 수 없습니다.");
            }
            
            log.info("카카오 사용자 정보 조회 성공. User ID: {}", kakaoUserInfo.get("id"));
        } catch (HttpClientErrorException.Unauthorized e) {
            log.error("카카오 토큰 인증 실패: {}", e.getMessage());
            throw new IllegalArgumentException("인증 실패: 유효하지 않은 카카오 토큰입니다.", e);
        } catch (Exception e) {
            log.error("카카오 API 호출 실패: {}", e.getMessage(), e);
            throw new IllegalStateException("카카오 사용자 정보를 가져오는 중 오류가 발생했습니다.", e);
        }

        // 3. 카카오 사용자 정보 파싱
        OAuth2UserInfo oAuth2UserInfo = OAuth2UserInfoFactory.getOAuth2UserInfo("kakao", kakaoUserInfo);
        String email = oAuth2UserInfo.getEmail();
        String name = oAuth2UserInfo.getName();

        if (email == null || email.isEmpty()) {
            throw new IllegalArgumentException("카카오 계정에서 이메일 정보를 가져올 수 없습니다. 이메일 동의가 필요합니다.");
        }

        // 4. DB에서 사용자 조회 또는 생성
        User user = userRepository.findByEmailAndProvider(email, "kakao")
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .name(name != null ? name : "카카오사용자")
                            .email(email)
                            .provider("kakao")
                            .build();
                    return userRepository.save(newUser);
                });

        log.info("사용자 확인/생성 완료. User ID: {}, Email: {}", user.getId(), user.getEmail());

        // 5. CustomUserDetails 생성
        CustomUserDetails userDetails = new CustomUserDetails(
                user.getId(),
                user.getUuid(),
                user.getName(),
                user.getEmail(),
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );

        Authentication authentication = new UsernamePasswordAuthenticationToken(
                userDetails, 
                "", 
                userDetails.getAuthorities()
        );

        // 6. JWT 토큰 생성
        String accessToken = jwtUtil.createAccessToken(authentication);
        String refreshToken = jwtUtil.createRefreshToken(authentication);

        // 7. Redis에 Refresh Token 저장
        redisTemplate.opsForValue().set(
                "RT:" + user.getEmail(),
                refreshToken,
                jwtUtil.getRefreshTokenExpirationMs(),
                TimeUnit.MILLISECONDS
        );

        log.info("소셜 로그인 완료. User: {}, AccessToken 발급 완료", user.getEmail());

        return new LoginResponse(accessToken, refreshToken);
    }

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
