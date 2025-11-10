package com.ssafy.backend.common.auth.oauth2;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
@RequiredArgsConstructor
public class CustomFailureHandler extends SimpleUrlAuthenticationFailureHandler {

    @Value("${mobile.redirect-uri}")
    private String mobileRedirectUri;

    @Value("${backend.base-url}")
    private String backendBaseUrl;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {

        log.error("OAuth2 인증 실패: {}", exception.getMessage());

        String userAgent = request.getHeader("User-Agent");
        String errorMessage = URLEncoder.encode("소셜 로그인 실패: " + exception.getMessage(),
                StandardCharsets.UTF_8);

        boolean isMobileApp = userAgent != null &&
                (userAgent.contains("Android") || userAgent.contains("iPhone") ||
                        userAgent.contains("iPad") || userAgent.contains("Mobile"));

        String redirectUrl;
        if (isMobileApp) {
            log.info("모바일 앱 실패 요청");
            redirectUrl = String.format("%s?error=%s", mobileRedirectUri, errorMessage);
        } else {
            log.info("웹 실패 요청");
            redirectUrl = String.format("%s/api/v1/auth/login?error=%s", backendBaseUrl, errorMessage);
        }

        getRedirectStrategy().sendRedirect(request, response, redirectUrl);
    }
}
