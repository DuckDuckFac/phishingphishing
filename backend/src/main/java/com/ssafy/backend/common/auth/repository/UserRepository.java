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
}
