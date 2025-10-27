package com.ssafy.backend.common.auth.service;

import com.ssafy.backend.common.auth.entity.User;
import com.ssafy.backend.common.auth.oauth2.OAuth2UserInfo;
import com.ssafy.backend.common.auth.oauth2.OAuth2UserInfoFactory;
import com.ssafy.backend.common.auth.repository.UserRepository;
import com.ssafy.backend.common.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        // 1. 기본 OAuth2UserService를 통해 사용자 정보(attributes)를 가져옵니다.
        OAuth2User oAuth2User = super.loadUser(userRequest);
        Map<String, Object> attributes = oAuth2User.getAttributes();

        // 2. 소셜 로그인 제공자(provider)와 사용자 정보를 파싱합니다.
        // 현재는 카카오만 가정하지만, 다른 제공자(구글, 네이버 등)를 위해 확장 가능합니다.
        String provider = userRequest.getClientRegistration().getRegistrationId();
        OAuth2UserInfo oAuth2UserInfo = OAuth2UserInfoFactory.getOAuth2UserInfo(provider, attributes);

        String email = oAuth2UserInfo.getEmail();

        // 3. DB에서 사용자를 조회하거나, 없으면 새로 생성(회원가입)합니다.
        User user = userRepository.findByEmailAndProvider(email, provider)
                .orElseGet(() -> {
                    User newUser = User.builder()
                            .name(oAuth2UserInfo.getName())
                            .email(email)
                            .provider(provider)
                            .build();
                    return userRepository.save(newUser);
                });

        // 4. 최종적으로 CustomUserDetails 객체를 생성하여 반환합니다.
        // 이 객체는 이후 CustomSuccessHandler에서 사용됩니다.
        return new CustomUserDetails(user, attributes);
    }
}
