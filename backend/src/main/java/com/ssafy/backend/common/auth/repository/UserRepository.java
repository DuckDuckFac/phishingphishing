package com.ssafy.backend.common.auth.repository;

import com.ssafy.backend.common.auth.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;


public interface UserRepository extends JpaRepository<User, Long> {

    /**
     * 이메일과 소셜 로그인 제공자를 통해 사용자를 조회합니다.
     * OAuth2 로그인 시, 이미 가입된 사용자인지 확인하기 위해 사용됩니다.
     * @param email 사용자의 이메일
     * @param provider 소셜 로그인 제공자 (e.g., "kakao", "google")
     * @return Optional<User>
     */
    Optional<User> findByEmailAndProvider(String email, String provider);

    /**
     * [추가된 메서드]
     * 이메일을 통해 사용자를 조회합니다.
     * 주로 토큰 인증이나 재발급 시 사용자를 찾는 데 활용됩니다.
     * @param email 사용자의 이메일
     * @return Optional<User> 사용자가 존재하지 않을 경우를 대비해 Optional로 반환합니다.
     */
    Optional<User> findByEmail(String email);
}