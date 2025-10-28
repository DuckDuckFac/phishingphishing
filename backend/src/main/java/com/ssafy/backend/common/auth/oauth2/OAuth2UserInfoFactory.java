package com.ssafy.backend.common.auth.oauth2;

import java.util.Map;

public class OAuth2UserInfoFactory {

    public static OAuth2UserInfo getOAuth2UserInfo(String providerType, Map<String, Object> attributes) {
        if (providerType.equalsIgnoreCase("kakao")) {
            return new KakaoOAuth2UserInfo(attributes);
        }
        // else if (providerType.equalsIgnoreCase("google")) {
        //     return new GoogleOAuth2UserInfo(attributes);
        // }
        // else if (providerType.equalsIgnoreCase("naver")) {
        //     return new NaverOAuth2UserInfo(attributes);
        // }

        throw new IllegalArgumentException("지원하지 않는 소셜 로그인 제공자입니다: " + providerType);
    }
}
