# =================================================
# 1. 빌드(Build) 스테이지: 애플리케이션을 빌드합니다.
# =================================================
FROM eclipse-temurin:21-jdk-jammy as builder

# 작업 디렉토리 설정
WORKDIR /app

# Gradle 래퍼와 빌드 파일을 먼저 복사하여 의존성 캐싱을 활용합니다.
COPY gradlew .
COPY gradle ./gradle
COPY build.gradle .
COPY settings.gradle .

# gradlew 실행 권한 부여
RUN chmod +x ./gradlew

# 의존성을 다운로드합니다. (BuildKit 캐시 마운트 활용)
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew dependencies

# 나머지 소스 코드를 복사합니다.
COPY src ./src

# 테스트를 제외하고 애플리케이션을 빌드합니다. (BuildKit 캐시 마운트 활용)
RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew clean build -x test --no-daemon

# =================================================
# 2. 실행(Run) 스테이지: 빌드된 애플리케이션을 실행합니다.
# =================================================
FROM eclipse-temurin:21-jre-jammy

# 작업 디렉토리 설정
WORKDIR /app

# 애플리케이션이 사용할 포트를 노출합니다. (기본 8080)
EXPOSE 8080

# 빌드 스테이지에서 생성된 JAR 파일을 복사합니다.
# build.gradle의 version과 settings.gradle의 rootProject.name에 따라 파일명이 결정됩니다.
COPY --from=builder /app/build/libs/backend-0.0.1-SNAPSHOT.jar .

# 애플리케이션을 실행합니다.
ENTRYPOINT ["java", "-jar", "backend-0.0.1-SNAPSHOT.jar"]
