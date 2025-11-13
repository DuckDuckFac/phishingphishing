# Docker Registry 설정

이 디렉토리는 `htpasswd` 인증을 사용하여 Docker Compose로 프라이빗 Docker Registry를 설정하는 방법을 제공합니다. 이를 통해 인프라 내에서 Docker 이미지를 비공개로 저장하고 관리할 수 있습니다.

## 전제 조건

시작하기 전에 다음이 설치되어 있는지 확인하십시오:

- **Docker:** [Docker 설치](https://docs.docker.com/get-docker/)
- **Docker Compose:** [Docker Compose 설치](https://docs.docker.com/compose/install/)
- **`htpasswd` 유틸리티:** 일반적으로 Debian/Ubuntu에서는 `apache2-utils` 패키지의 일부이며 CentOS/RHEL에서는 `httpd-tools`의 일부입니다.
  - Debian/Ubuntu에서: `sudo apt-get update && sudo apt-get install apache2-utils`
  - CentOS/RHEL에서: `sudo yum install httpd-tools`

## 설정

1.  **`htpasswd` 파일 생성:**
    이 파일은 Docker Registry에 액세스하기 위한 사용자 이름과 해시된 비밀번호를 저장합니다. `jenkins`를 원하는 사용자 이름으로 바꾸고 `your_secure_password`를 강력한 비밀번호로 바꾸십시오.

    ```bash
    htpasswd -Bbn jenkins your_secure_password > ./auth/htpasswd
    ```

    더 많은 사용자를 추가하려면 `-Bbn` 플래그 없이 `-b` 플래그를 사용하여 명령을 다시 실행하여 추가하십시오:

    ```bash
    htpasswd -b ./auth/htpasswd <새_사용자_이름> <새_비밀번호>
    ```

2.  **`htpasswd` 파일에 적절한 권한 설정:**

    ```bash
    chmod 600 ./auth/htpasswd
    ```

3.  **Docker Registry 시작:**
    터미널에서 이 디렉토리로 이동하여 다음을 실행하십시오:

    ```bash
    docker-compose up -d
    ```

    이렇게 하면 Docker Registry가 백그라운드에서 시작됩니다.

## 사용법

레지스트리가 실행되면 Docker CLI를 사용하여 상호 작용할 수 있습니다.

1.  **레지스트리에 로그인:**
    `htpasswd` 파일에 설정한 사용자 이름과 비밀번호를 사용하여 로그인해야 합니다. `your_registry_host:5000`을 레지스트리에 액세스할 수 있는 실제 호스트 및 포트로 바꾸십시오 (예: 프록시 없이 로컬에서 실행하는 경우 `localhost:5000` 또는 `docker compose`에서 구성한 도메인).

    ```bash
    docker login your_registry_host:5000
    ```

2.  **이미지 태그 지정:**
    이미지를 푸시하기 전에 레지스트리 주소로 태그를 지정해야 합니다. `my_local_image:latest`를 이미지 이름과 태그로 바꾸고 `your_registry_host:5000`을 레지스트리 주소로 바꾸십시오.

    ```bash
    docker tag my_local_image:latest your_registry_host:5000/my_image:latest
    ```

3.  **이미지 푸시:**
    태그가 지정된 이미지를 프라이빗 레지스트리로 푸시합니다.

    ```bash
    docker push your_registry_host:5000/my_image:latest
    ```

4.  **이미지 풀:**
    프라이빗 레지스트리에서 이미지를 풀하려면:

    ```bash
    docker pull your_registry_host:5000/my_image:latest
    ```

## 구성

Docker Registry는 `docker-compose.yml` 파일을 통해 구성됩니다.

- **`REGISTRY_HTTP_ADDR`**: 컨테이너 내부에서 레지스트리가 수신하는 주소와 포트를 정의합니다.
- **`REGISTRY_STORAGE_FILESYSTEM_ROOTDIRECTORY`**: 이미지 데이터가 저장되는 컨테이너 내부의 경로입니다. 이는 호스트의 `./data` 디렉토리에 매핑됩니다.
- **`REGISTRY_AUTH_HTPASSWD_PATH`**: 컨테이너 내부의 `htpasswd` 파일 경로입니다. 이는 호스트의 `./auth` 디렉토리에 매핑됩니다.
- **`networks`**: 레지스트리는 `nginx-proxy-manager_default` 네트워크에 연결됩니다. 이는 `nginx-proxy-manager` 인스턴스 뒤에서 사용될 의도임을 나타내며, `nginx-proxy-manager`는 SSL 종료를 처리하고 사용자 지정 도메인에서 레지스트리를 노출합니다. `nginx-proxy-manager`를 사용하지 않는 경우 네트워크 구성을 조정하거나 포트를 직접 노출해야 할 수 있습니다.

## Nginx 프록시 설정 (선택 사항)

Docker Registry를 Nginx (또는 Nginx Proxy Manager) 뒤에 프록시하는 경우, Docker Registry의 정상적인 작동을 위해 특정 Nginx 설정이 필요합니다. 다음은 필수적인 설정 예시입니다.

```nginx
# Docker Registry 최적화 설정
client_max_body_size 0;
chunked_transfer_encoding on;
proxy_buffering off;
proxy_request_buffering off;

# 기본 프록시 헤더
proxy_set_header Host $http_host;
proxy_set_header X-Real-IP $remote_addr;
proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
proxy_set_header X-Forwarded-Proto $scheme;

# Docker Registry 전용 헤더
proxy_set_header Docker-Content-Digest $upstream_http_docker_content_digest;
proxy_set_header Docker-Distribution-Api-Version registry/2.0;
```

- **`client_max_body_size 0;`**: Docker 이미지는 매우 클 수 있으므로, 클라이언트가 업로드할 수 있는 최대 본문 크기를 무제한으로 설정합니다.
- **`chunked_transfer_encoding on;`**: Docker Registry는 청크 전송 인코딩을 사용하므로 이를 활성화해야 합니다.
- **`proxy_buffering off;`**, **`proxy_request_buffering off;`**: Docker Registry는 스트리밍 방식으로 데이터를 전송하므로 프록시 버퍼링을 비활성화하여 성능을 향상시키고 타임아웃 문제를 방지합니다.
- **`proxy_set_header ...`**: Docker Registry가 클라이언트의 실제 IP 주소, 호스트 이름 및 프로토콜을 올바르게 인식하도록 프록시 헤더를 설정합니다. 특히 `Docker-Content-Digest` 및 `Docker-Distribution-Api-Version` 헤더는 Docker Registry API와의 호환성을 위해 필수적입니다.

## 레지스트리 중지

Docker Registry를 중지하고 컨테이너를 제거하려면:

```bash
docker-compose down
```

컨테이너, 네트워크 및 볼륨을 중지하고 제거하려면:

```bash
docker-compose down -v
```