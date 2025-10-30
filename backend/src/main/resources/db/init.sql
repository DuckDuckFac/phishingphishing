CREATE TABLE users (
   id BIGINT AUTO_INCREMENT PRIMARY KEY,
   uuid VARCHAR(255) NOT NULL UNIQUE,
   name VARCHAR(255) NOT NULL,
   email VARCHAR(255) NOT NULL,
   provider VARCHAR(255) NOT NULL,
   created_at DATETIME(6) NOT NULL,
   updated_at DATETIME(6) NOT NULL,
   UNIQUE KEY uk_users_email_provider (email, provider) -- 이메일과 provider 조합의 유니크 키 추가 (권장)
);