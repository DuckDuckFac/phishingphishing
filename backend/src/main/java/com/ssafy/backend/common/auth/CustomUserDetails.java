package com.ssafy.backend.common.auth;

import com.ssafy.backend.common.auth.entity.User; // User 엔티티 경로에 맞게 수정
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;

@Getter
public class CustomUserDetails implements UserDetails, OAuth2User {

    // 우리 서비스의 사용자 정보
    private final Long id;
    private final String uuid;
    private final String name;
    private final String email;

    // Spring Security & OAuth2 관련 정보
    private final Collection<? extends GrantedAuthority> authorities;
    private Map<String, Object> attributes;

    /**
     * 1. 일반적인 DB 기반 User 객체를 위한 생성자 (소셜 로그인 시 사용)
     * CustomOAuth2UserService에서 DB에 저장된 User 엔티티를 받아 사용합니다.
     */
    public CustomUserDetails(User user, Map<String, Object> attributes) {
        this.id = user.getId();
        this.uuid = user.getUuid();
        this.name = user.getName();
        this.email = user.getEmail();
        this.authorities = Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"));
        this.attributes = attributes;
    }

    /**
     * 2. JWT 토큰에서 인증 정보를 복원하기 위한 생성자
     * JwtUtil의 getAuthentication 메서드에서 사용됩니다.
     */
    public CustomUserDetails(Long id, String uuid, String name, String email, Collection<? extends GrantedAuthority> authorities) {
        this.id = id;
        this.uuid = uuid;
        this.name = name;
        this.email = email;
        this.authorities = authorities;
        this.attributes = null; // JWT로 만들었을 때는 OAuth2 속성이 없으므로 null
    }

    // ========== UserDetails 인터페이스 메서드 구현 ==========

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null; // 비밀번호는 사용하지 않음
    }

    @Override
    public String getUsername() {
        // Spring Security에서 사용자를 식별하는 주요 값. 이메일을 사용합니다.
        return this.email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    // ========== OAuth2User 인터페이스 메서드 구현 ==========

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public String getName() {
        // OAuth2 제공자로부터 받은 사용자의 고유 ID. attributes 맵 안에 있습니다.
        // 카카오의 경우 "id" 라는 키로 제공됩니다.
        return attributes.get("id").toString();
    }
}
