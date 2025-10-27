package com.ssafy.backend.common.aspect;

import com.ssafy.backend.common.auth.CustomUserDetails;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.stereotype.Component;

@Slf4j
@Aspect
@Component
public class LoggingAspect {

    /**
     * CustomOAuth2UserService의 loadUser 메서드를 대상으로 하는 Pointcut 정의
     */
    @Pointcut("execution(* com.ssafy.backend.common.auth.service.CustomOAuth2UserService.loadUser(..))")
    private void loadUserPointcut() {}

    /**
     * loadUser 메서드 실행 전에 호출되는 Advice
     */
    @Before("loadUserPointcut()")
    public void logBefore(JoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        if (args.length > 0 && args[0] instanceof OAuth2UserRequest) {
            OAuth2UserRequest userRequest = (OAuth2UserRequest) args[0];
            String provider = userRequest.getClientRegistration().getRegistrationId();
            log.info("===== [AOP] 소셜 로그인 요청 시작 =====");
            log.info("Provider: {}", provider);
            log.info("Access Token: {}", userRequest.getAccessToken().getTokenValue());
        }
    }

    /**
     * loadUser 메서드가 성공적으로 실행된 후, 반환값을 가지고 호출되는 Advice
     */
    @AfterReturning(pointcut = "loadUserPointcut()", returning = "result")
    public void logAfterReturning(JoinPoint joinPoint, Object result) {
        if (result instanceof CustomUserDetails) {
            CustomUserDetails userDetails = (CustomUserDetails) result;
            log.info("===== [AOP] 사용자 정보 로드 및 처리 완료 =====");
            log.info("User Email: {}", userDetails.getEmail());
            log.info("User Name: {}", userDetails.getName());
            log.info("Authorities: {}", userDetails.getAuthorities());
        }
        log.info("=========================================");
    }
}
