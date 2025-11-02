package com.ssafy.backend.common.auth;

import com.ssafy.backend.common.auth.utils.JwtAuthenticationFilter;
import com.ssafy.backend.common.auth.service.CustomOAuth2UserService;
import com.ssafy.backend.common.auth.oauth2.CustomSuccessHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final CustomJwtAuthenticationEntryPoint customJwtAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final CustomOAuth2UserService oAuth2UserService;
    private final CustomSuccessHandler customSuccessHandler;

    private static final String[] AUTH_WHITELIST = {
            "/",
            // "/**",
            // "/error",
            "/login/oauth2/code/**",
            "/login/oauth2/authorization/**", // 소셜 로그인 API (POST)
            "/oauth2/authorization/**",
            "/swagger-ui/**",
            "/v3/api-docs/**",
            "/api/v1/auth/**"
    };

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // 1. CORS 설정
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // 2. Stateless 서버를 위한 기본 설정
                .csrf(AbstractHttpConfigurer::disable) // CSRF 보호 비활성화
                .formLogin(AbstractHttpConfigurer::disable) // 폼 로그인 방식 비활성화
                .httpBasic(AbstractHttpConfigurer::disable) // HTTP Basic 인증 방식 비활성화
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // 세션 사용 안함

                // 3. OAuth2 소셜 로그인 설정
                .oauth2Login(oauth -> oauth
                        .userInfoEndpoint(info -> info.userService(oAuth2UserService)) // 사용자 정보 처리
                        .successHandler(customSuccessHandler) // 로그인 성공 후 JWT 발급
                )

                // 4. API 요청에 대한 인가 규칙 및 JWT 필터 추가
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(AUTH_WHITELIST).permitAll() // 허용 목록은 인증 없이 접근 가능
                        .anyRequest().authenticated() // 그 외 모든 요청은 인증 필요
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class) // JWT 필터 등록

                // 5. 예외 처리 설정
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(customJwtAuthenticationEntryPoint) // 인증 실패 시 처리
                        .accessDeniedHandler(customAccessDeniedHandler) // 인가(권한) 실패 시 처리
                );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        // 안드로이드 앱 통신에서는 Origin을 와일드카드(*)로 설정해도 무방한 경우가 많습니다.
        configuration.setAllowedOrigins(List.of("*"));
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        // Credentials는 true로 설정하면 특정 Origin을 명시해야 하므로, 여기서는 false가 더 적합할 수 있습니다.
        // configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
