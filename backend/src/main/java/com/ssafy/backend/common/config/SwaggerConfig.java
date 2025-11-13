package com.ssafy.backend.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Value("${backend.base-url}")
    private String backendBaseUrl;

    @Bean
    public OpenAPI openAPI() {
        // API 문서의 기본 정보 설정
        Info info = new Info()
                .title("프로젝트 API 문서")
                .version("1.0.0")
                .description("소셜 로그인 및 전체 API 명세서");

        // 서버 URL 설정
        Server server = new Server()
                .url(backendBaseUrl)
                .description("Backend Server");

        // JWT 인증 처리를 위한 SecurityScheme 설정
        String jwtSchemeName = "bearerAuth";
        SecurityRequirement securityRequirement = new SecurityRequirement().addList(jwtSchemeName);
        Components components = new Components()
                .addSecuritySchemes(jwtSchemeName, new SecurityScheme()
                        .name(jwtSchemeName)
                        .type(SecurityScheme.Type.HTTP) // HTTP 방식
                        .scheme("bearer")
                        .bearerFormat("JWT")); // 토큰 형식은 JWT

        return new OpenAPI()
                .info(info)
                .addServersItem(server)
                .addSecurityItem(securityRequirement)
                .components(components);

    }
}
