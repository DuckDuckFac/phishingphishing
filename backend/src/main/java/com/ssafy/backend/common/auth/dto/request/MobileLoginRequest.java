package com.ssafy.backend.common.auth.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class MobileLoginRequest {
    private String kakaoAccessToken;  // 카카오 SDK에서 받은 액세스 토큰
    private String provider;           // "kakao"
}
