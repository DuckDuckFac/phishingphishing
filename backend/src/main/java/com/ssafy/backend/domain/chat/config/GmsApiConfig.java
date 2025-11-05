package com.ssafy.backend.domain.chat.config;
// GmsApiConfig.java - 변경 없음
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class GmsApiConfig {

    @Value("${gms.api.key}")
    private String apiKey;

    @Value("${gms.api.url}")
    private String apiUrl;

    @Bean
    public WebClient gmsWebClient() {
        return WebClient.builder()
                .baseUrl(apiUrl) // baseUrl이 환경 변수 값으로 동적 설정됩니다.
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .defaultHeader("Content-Type", "application/json")
                .build();
    }
}
