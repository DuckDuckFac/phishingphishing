# Docker Compose를 이용한 GitLab Runner

이 디렉토리에는 자체 호스팅 GitLab Runner를 설정하기 위한 `docker-compose.yml` 파일이 포함되어 있습니다.

## 서비스

- **gitlab-runner**: 이 서비스는 `gitlab/gitlab-runner:v18.5.0` 이미지를 사용하여 GitLab Runner를 실행합니다.

## 볼륨

- `./config:/etc/gitlab-runner`: 이 볼륨은 GitLab Runner의 설정을 유지하는 데 사용됩니다. 러너를 등록하면 `config` 디렉토리에 `config.toml` 파일이 생성됩니다.

## 사용 방법

1.  **GitLab Runner 컨테이너 시작:**

    ```sh
    docker-compose up -d
    ```

2.  **러너 등록:**
    GitLab 인스턴스에 러너를 등록해야 합니다. GitLab 프로젝트 또는 관리자 영역(`CI/CD` 설정)에서 등록 토큰을 찾으세요.

    다음 명령을 실행하고 대화형 프롬프트에 따라 진행하세요:

    ```sh
    docker exec -it gitlab-runner gitlab-runner register
    ```

    입력해야 할 정보:

    - GitLab 인스턴스 URL (예: `https://gitlab.com/`).
    - 등록 토큰.
    - 러너에 대한 설명.
    - 러너에 대한 태그 (예: `docker, linux`).
    - 실행기(executor). `docker`를 선택하세요.
    - 기본 Docker 이미지 (예: `docker:stable`).

3.  **확인:**
    등록이 완료되면 `./config` 디렉토리에 `config.toml` 파일이 생성됩니다. 이제 GitLab 프로젝트의 CI/CD 설정에서 러너를 확인할 수 있습니다.