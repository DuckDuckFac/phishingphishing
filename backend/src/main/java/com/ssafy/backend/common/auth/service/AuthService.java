package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.dto.request.SocialLoginRequest;
import com.ssafy.backend.common.auth.dto.response.LoginResponse;

public interface AuthService {

    /**
     * 소셜 로그인을 처리합니다.
     * 소셜 제공자의 액세스 토큰을 검증하고, 사용자 정보를 조회/생성한 후 JWT를 발급합니다.
     * @param request 소셜 로그인 요청 (provider, accessToken)
     * @return 발급된 Access Token과 Refresh Token이 담긴 응답
     */
    LoginResponse socialLogin(SocialLoginRequest request);

    /**
     * 사용자를 로그아웃 처리합니다.
     * Refresh Token을 삭제하고 Access Token을 블랙리스트에 등록합니다.
     * @param accessToken 로그아웃할 사용자의 Access Token
     */
    void logout(String accessToken);

    /**
     * Access Token을 재발급합니다.
     * @param refreshToken 재발급에 사용할 유효한 Refresh Token
     * @return 새로 발급된 Access Token과 Refresh Token이 담긴 응답
     */
    LoginResponse reissueToken(String refreshToken);

    /**
     * 카카오 토큰을 검증하고 사용자를 로그인 처리합니다.
     * @param kakaoAccessToken 카카오에서 발급받은 액세스 토큰
     * @param provider 제공자 ("kakao")
     * @return JWT 토큰이 담긴 LoginResponse
     */
    LoginResponse validateKakaoTokenAndLogin(String kakaoAccessToken, String provider);

}
