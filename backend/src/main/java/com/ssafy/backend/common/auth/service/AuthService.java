package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.dto.response.LoginResponse;

public interface AuthService {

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
}
