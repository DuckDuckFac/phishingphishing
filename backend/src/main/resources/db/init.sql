CREATE TABLE `users` (
    `id`         BIGINT         NOT NULL AUTO_INCREMENT COMMENT '사용자 고유 ID',
    `uuid`       VARCHAR(255)   NOT NULL COMMENT '사용자 식별을 위한 UUID',
    `name`       VARCHAR(255)   NOT NULL COMMENT '사용자 이름 또는 닉네임',
    `email`      VARCHAR(255)   NOT NULL COMMENT '로그인 이메일',
    `provider`   VARCHAR(255)   NOT NULL COMMENT '소셜 로그인 제공자 (e.g., kakao, google)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_email_provider` (`email`, `provider`) COMMENT '이메일과 제공자 조합은 유일해야 함'
) COMMENT '사용자 정보 테이블';