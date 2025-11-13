package com.ssafy.backend.common.auth.utils;

import com.ssafy.backend.common.auth.CustomUserDetails;
import io.jsonwebtoken.*;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.stream.Collectors;

@Slf4j
@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-token-expire-length}")
    private long accessTokenExpirationMs;

    @Getter
    @Value("${jwt.refresh-token-expire-length}")
    private long refreshTokenExpirationMs;

    private SecretKey key;

    @PostConstruct
    public void init() {
        byte[] keyBytes = Decoders.BASE64.decode(secret);
        this.key = Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Access Token 생성 메서드
     * CustomUserDetails 정보를 바탕으로 주요 정보를 클레임에 담습니다.
     */
    public String createAccessToken(Authentication authentication) {
        CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();

        String authorities = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));

        long now = (new Date()).getTime();
        Date validity = new Date(now + this.accessTokenExpirationMs);

        return Jwts.builder()
                .subject(userDetails.getEmail()) // subject는 이메일로 설정
                .claim("id", userDetails.getId())
                .claim("uuid", userDetails.getUuid())
                // .claim("name", userDetails.getName()) // 'name' 클레임으로 통일
                .claim("name", userDetails.getUsername()) // 아래 2번에서 추가할 메서드
                .claim("auth", authorities)
                .issuedAt(new Date())
                .expiration(validity)
                .signWith(key)
                .compact();
    }

    /**
     * Refresh Token 생성 메서드
     */
    public String createRefreshToken(Authentication authentication) {
        long now = (new Date()).getTime();
        Date validity = new Date(now + this.refreshTokenExpirationMs);

        return Jwts.builder()
                .subject(authentication.getName()) // 여기서는 Principal의 이름(email)을 사용
                .issuedAt(new Date())
                .expiration(validity)
                .signWith(key)
                .compact();
    }

    /**
     * 토큰에서 인증 정보 추출 메서드
     * 클레임 정보를 바탕으로 CustomUserDetails 객체를 복원합니다.
     */
    public Authentication getAuthentication(String token) {
        Claims claims = parseClaims(token);

        Collection<? extends GrantedAuthority> authorities =
                Arrays.stream(claims.get("auth", String.class).split(","))
                        .filter(auth -> !auth.trim().isEmpty())
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toList());

        // JWT 클레임으로 CustomUserDetails 생성
        CustomUserDetails principal = new CustomUserDetails(
                claims.get("id", Long.class),
                claims.get("uuid", String.class),
                claims.get("name", String.class),
                claims.getSubject(), // email
                authorities
        );

        return new UsernamePasswordAuthenticationToken(principal, token, authorities);
    }

    /**
     * 토큰 유효성 검증 메서드
     */
    public boolean validateToken(String token) {
        try {
            Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
            return true;
        } catch (io.jsonwebtoken.security.SecurityException | MalformedJwtException e) {
            log.warn("잘못된 JWT 서명입니다. Token: {}", token);
        } catch (ExpiredJwtException e) {
            log.warn("만료된 JWT 토큰입니다. Token: {}", token);
        } catch (UnsupportedJwtException e) {
            log.warn("지원되지 않는 JWT 토큰입니다. Token: {}", token);
        } catch (IllegalArgumentException e) {
            log.warn("JWT 토큰이 잘못되었습니다. Token: {}", token);
        }
        return false;
    }

    /**
     * 토큰 만료 시간 계산 메서드 (블랙리스트용)
     */
    public Long getExpiration(String token) {
        Date expiration = parseClaims(token).getExpiration();
        long now = new Date().getTime();
        return (expiration.getTime() - now);
    }

    /**
     * 토큰 파싱 메서드 (최신 jjwt 라이브러리 방식)
     */
    private Claims parseClaims(String token) {
        try {
            return Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            return e.getClaims(); // 토큰이 만료되어도 클레임 정보는 읽을 수 있도록 처리
        }
    }

    public String getEmailFromToken(String token) {
        return parseClaims(token).getSubject();
    }
}
