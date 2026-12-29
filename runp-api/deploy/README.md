# RunP 백엔드 배포 가이드 (AWS Lightsail)

## 0. 구성

```
인터넷 ──80/443──▶ nginx (호스트, TLS 종료) ──▶ 127.0.0.1:8080 app 컨테이너
                                                    │  (compose 내부 네트워크)
                                                    ├─▶ postgres:5432  (외부 포트 없음, named volume)
                                                    └─▶ redis:6379     (외부 포트 없음, AOF volume)
```

| 브랜치 | 서버 | 메모리 | compose 프로젝트 | Spring 프로파일 |
|---|---|---|---|---|
| `dev` | dev 서버 | 2GB | `runp-dev` | `dev` |
| `main` | main 서버 | 4GB | `runp-prod` | `prod` |

이미지는 CI(`.github/workflows/deploy.yml`)가 빌드해서 GHCR에 올리고, 서버에서는 `pull`만 한다(서버에서 빌드하지 않음). 자동 배포 설정은 [9장](#9-github-actions-자동-배포) 참고.

### 이 디렉터리의 파일

| 파일 | 서버 위치 | 설명 |
|---|---|---|
| `docker-compose.yml` | `/opt/runp/docker-compose.yml` | app / postgres / redis 정의 |
| `.env.dev.example`, `.env.prod.example` | `/opt/runp/.env` 로 복사 | 환경별 값 템플릿 (실제 `.env` 는 커밋 금지) |
| `scripts/deploy.sh` | `/opt/runp/scripts/deploy.sh` | compose 파일 검증·교체 → pull → healthy 대기 (CI 가 SSH 로 실행) |
| `scripts/backup-db.sh` | `/opt/runp/scripts/backup-db.sh` | pg_dump → S3 업로드 → 보관 기간 정리 |
| `nginx/runp-api-http.conf.template` | `/etc/nginx/sites-available/` | 80: ACME 인증 + HTTPS 리다이렉트 |
| `nginx/runp-api-https.conf.template` | `/etc/nginx/sites-available/` | 443: TLS + 프록시 |
| `nginx/runp-proxy.conf` | `/etc/nginx/snippets/` | 프록시 헤더·타임아웃 공통 설정 |
| `docker-compose.local.yml`, `.env.local.example` | (로컬 전용) | 로컬에서 소스 빌드 + DB/Redis 포트를 127.0.0.1 로 노출 |

---

## 1. 서버 최초 준비 (Ubuntu 24.04 LTS 기준)

### 1-1. Lightsail 콘솔
- **고정 IP(Static IP)** 를 인스턴스에 붙이고, DNS A 레코드(`API_DOMAIN` 또는 `DEV_API_DOMAIN`)를 그 IP로 지정한다.
- **방화벽(Networking 탭)**: IPv4 는 `22`, `80`, `443`, IPv6 는 `80`, `443` 만 연다. `8080`·`5432`·`6379` 는 열지 않는다.
  compose 는 app 을 `127.0.0.1:8080` 에만 바인딩하고 postgres/redis 는 포트를 publish 하지 않는다.
- `22` 를 내 IP 로만 제한하면 GitHub Actions(접속 IP 가 매번 바뀜)가 SSH 배포를 못 한다. 키 인증만 허용되는 상태(Lightsail Ubuntu 기본값)로 전체에 열어 두고, 배포 키는 9-2 대로 따로 관리한다.

### 1-2. 타임존·스왑·커널 설정
```bash
sudo timedatectl set-timezone Asia/Seoul

# 스왑 2GB (dev 2GB 서버는 필수, main 도 권장)
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab

# 스왑은 비상용으로만, Redis 백그라운드 저장(fork) 실패 방지
printf 'vm.swappiness=10\nvm.overcommit_memory=1\n' | sudo tee /etc/sysctl.d/99-runp.conf
sudo sysctl --system
```

### 1-3. Docker Engine + compose 플러그인
```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "$VERSION_CODENAME") stable" \
  | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo usermod -aG docker "$USER"   # 다시 로그인해야 적용
```

---

## 2. 앱 배치

### 2-1. 파일 배치와 `.env` 작성
```bash
sudo install -d -o "$USER" -g "$USER" /opt/runp /opt/runp/scripts
# 로컬에서: scp deploy/.env.prod.example <server>:/opt/runp/
#           scp -r deploy/nginx <server>:/opt/runp/
# (docker-compose.yml 과 scripts/ 는 CI 가 배포할 때마다 올려 준다. CI 없이 띄울 때만 직접 복사)
cd /opt/runp
cp .env.prod.example .env        # dev 서버는 .env.dev.example
chmod 600 .env

# 비밀값 생성 예시 (출력값을 .env 의 CHANGE_ME 자리에 넣는다)
openssl rand -hex 24      # DB_PASSWORD, REDIS_PASSWORD
openssl rand -base64 48   # JWT_SECRET
```
- dev 와 prod 는 서로 다른 비밀값을 쓴다.
- 비밀번호는 영숫자만 쓴다 (`$`, `#`, 따옴표가 들어가면 compose/.env 해석이 꼬인다).

### 2-2. GHCR 로그인 (수동으로 pull 할 때만)
CI 배포는 매번 job 동안만 유효한 `GITHUB_TOKEN` 으로 로그인하고 끝나면 로그아웃하므로, 서버에 토큰을 남길 필요가 없다.
CI 없이 private 이미지를 직접 pull 할 때만 `read:packages` 권한 토큰으로 로그인하고, 끝나면 로그아웃한다.
```bash
echo "<GHCR_TOKEN>" | docker login ghcr.io -u <github-username> --password-stdin
docker logout ghcr.io
```

### 2-3. 기동·확인
보통은 9장 설정 후 `dev`/`main` 에 푸시하면 CI 가 아래를 대신 한다. 수동으로 띄울 때:
```bash
cd /opt/runp
docker compose pull
docker compose up -d
docker compose ps                                   # 세 서비스가 (healthy) 인지
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/   # 응답 코드가 나오면 기동 완료 (현재 Security 기본값이라 401)
docker compose logs -f --tail=200 app
```

> **헬스체크**: 현재 Actuator 의존성이 없어서 app healthcheck 는 "`/` 가 5xx 미만으로 응답하는가"만 본다 (DB 연결 상태는 포함하지 않음).
> Actuator 를 추가하면 `docker-compose.yml` 의 app healthcheck 를 `/actuator/health` 로 바꾼다. 노출 범위 설정(`health` 만)은 `application*.yml` 에 이미 들어 있다.

> **스키마**: 앱이 기동할 때 Flyway 가 `src/main/resources/db/migration/V*.sql` 중 아직 적용되지 않은 것을 순서대로 실행하고,
> Hibernate 는 `ddl-auto: validate` 로 엔티티와 테이블이 맞는지만 검사한다. 사람이 서버 DB 에 DDL 을 직접 실행할 필요는 없다.
> - 엔티티를 바꿀 때는 같은 PR 에 다음 번호의 마이그레이션(`V2__설명.sql` …)을 함께 넣는다.
> - **이미 적용된 마이그레이션 파일은 고치지 않는다** (체크섬이 달라져 기동이 실패한다). 고칠 내용은 새 번호로 추가한다.
> - PostGIS 이미지가 필요하다 (`POSTGRES_IMAGE`, 기본값 `postgis/postgis:16-3.5-alpine`).

---

## 3. nginx + Let's Encrypt (HTTPS 필수)

브라우저 Geolocation·Wake Lock API 는 HTTPS 에서만 동작하므로 HTTPS 없이 운영하지 않는다.

```bash
sudo apt-get install -y nginx certbot gettext-base
sudo rm -f /etc/nginx/sites-enabled/default
sudo install -d /var/www/certbot

export API_DOMAIN=api.example.com          # dev 서버는 DEV_API_DOMAIN 값
cd /opt/runp/nginx                         # 2-1 에서 올린 deploy/nginx

# (1) 공통 프록시 설정 + 80 포트 블록만 먼저 활성화
sudo cp runp-proxy.conf /etc/nginx/snippets/runp-proxy.conf
envsubst '${API_DOMAIN}' < runp-api-http.conf.template  | sudo tee /etc/nginx/sites-available/runp-api-http.conf  > /dev/null
envsubst '${API_DOMAIN}' < runp-api-https.conf.template | sudo tee /etc/nginx/sites-available/runp-api-https.conf > /dev/null
sudo ln -sf /etc/nginx/sites-available/runp-api-http.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx

# (2) 인증서 발급 (webroot 방식, DNS 가 이 서버를 가리킨 뒤에 실행)
sudo certbot certonly --webroot -w /var/www/certbot -d "$API_DOMAIN" \
  --email <운영자 이메일> --agree-tos --no-eff-email

# (3) 443 블록 활성화
sudo ln -sf /etc/nginx/sites-available/runp-api-https.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
curl -sI "https://$API_DOMAIN/" | head -n 1    # TLS 가 붙고 앱 응답 코드가 오면 정상

# (4) 자동 갱신: certbot.timer 가 하루 두 번 돈다. 갱신 후 nginx 재적재 훅 등록
printf '#!/bin/sh\nsystemctl reload nginx\n' | sudo tee /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh > /dev/null
sudo chmod +x /etc/letsencrypt/renewal-hooks/deploy/reload-nginx.sh
sudo certbot renew --dry-run
systemctl list-timers | grep certbot
```

- `envsubst` 에 `'${API_DOMAIN}'` 을 꼭 넘긴다. 빼면 `$host` 같은 nginx 변수까지 빈 값으로 바뀐다.
- 업로드 한도는 nginx `client_max_body_size 12m` ↔ Spring `max-file-size 10MB / max-request-size 12MB` 로 맞춰 두었다. 바꿀 때는 둘을 같이 바꾼다.
- `/actuator/*` 는 nginx 가 404 로 막고 `/actuator/health` 만 앱으로 넘긴다 (Actuator 도입 대비. 지금은 앱에 해당 경로가 없다).

---

## 4. DB 백업

### 4-1. 백업 전용 IAM 사용자 (최소 권한)
앱의 S3 업로드용 사용자와 **다른** IAM 사용자를 만들고, 백업 버킷의 해당 prefix 에만 권한을 준다.
버킷은 퍼블릭 액세스 차단을 켜 두고, 가능하면 버전 관리를 켠다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Sid": "ListBackupPrefix",
      "Effect": "Allow",
      "Action": "s3:ListBucket",
      "Resource": "arn:aws:s3:::<BACKUP_BUCKET>",
      "Condition": { "StringLike": { "s3:prefix": ["postgres/prod/*"] } }
    },
    {
      "Sid": "ReadWriteBackupObjects",
      "Effect": "Allow",
      "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
      "Resource": "arn:aws:s3:::<BACKUP_BUCKET>/postgres/prod/*"
    }
  ]
}
```
- dev 서버용은 prefix 를 `postgres/dev/*` 로 바꾼 별도 사용자(또는 별도 버킷)를 쓴다.
- 보관 기간 정리를 S3 **수명 주기 규칙**(prefix `postgres/prod/`, N일 후 만료)으로 대신하면 `s3:DeleteObject` 를 빼서, 서버가 털려도 백업을 지울 수 없게 할 수 있다. 이때는 스크립트의 정리 단계가 권한 오류를 내므로 `BACKUP_RETENTION_DAYS` 를 수명 주기보다 길게 두거나 정리 블록을 지운다.

### 4-2. AWS CLI 와 프로필
```bash
sudo apt-get install -y unzip
curl -fsSL "https://awscli.amazonaws.com/awscli-exe-linux-x86_64.zip" -o /tmp/awscliv2.zip
unzip -q /tmp/awscliv2.zip -d /tmp && sudo /tmp/aws/install
aws configure --profile runp-backup     # 백업 전용 사용자 키, region ap-northeast-2
```

### 4-3. 수동 실행과 cron 등록
```bash
sudo install -d -m 700 -o "$USER" -g "$USER" /var/backups/runp
sudo install -d -o "$USER" -g "$USER" /var/log/runp
/opt/runp/scripts/backup-db.sh             # 먼저 한 번 수동으로 돌려 S3 에 파일이 생기는지 확인

crontab -e
# 매일 04:15 (서버 타임존 Asia/Seoul 기준)
15 4 * * * /opt/runp/scripts/backup-db.sh >> /var/log/runp/backup.log 2>&1
```
cron 은 docker 그룹에 속하고 `~/.aws` 프로필을 가진 같은 사용자로 등록한다.

### 4-4. 복구 (restore)
```bash
cd /opt/runp
BUCKET=<BACKUP_BUCKET>; PREFIX=postgres/prod
aws --profile runp-backup s3 ls "s3://$BUCKET/$PREFIX/"
aws --profile runp-backup s3 cp "s3://$BUCKET/$PREFIX/<파일명>.dump" /tmp/restore.dump

# (권장) 먼저 별도 DB 에 복원해서 내용 확인
docker compose exec -T postgres psql -U runp -d postgres -c 'CREATE DATABASE runp_restore OWNER runp;'
docker compose exec -T postgres pg_restore -U runp -d runp_restore --no-owner --exit-on-error < /tmp/restore.dump

# 운영 DB 교체: 앱을 멈추고 DB 를 다시 만든 뒤 복원
docker compose stop app
docker compose exec -T postgres psql -U runp -d postgres \
  -c 'DROP DATABASE IF EXISTS runp WITH (FORCE);' \
  -c 'CREATE DATABASE runp OWNER runp;'
docker compose exec -T postgres pg_restore -U runp -d runp --no-owner --exit-on-error < /tmp/restore.dump
docker compose start app
docker compose exec -T postgres psql -U runp -d postgres -c 'DROP DATABASE IF EXISTS runp_restore;'
rm -f /tmp/restore.dump
```
`runp`(DB/사용자명)는 `.env` 의 `DB_NAME` / `DB_USERNAME` 값으로 바꿔 쓴다.

---

## 5. 앱 이미지 업로드용 S3/CloudFront

Lightsail 에는 IAM Role 을 붙일 수 없어서, 업로드 전용 IAM 사용자의 액세스 키를 `.env` 의
`AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` 로 넣는다 (SDK 기본 자격증명 체인이 읽는다).

- 앱은 키가 없을 때 인스턴스 메타데이터(IMDS)로 내려가지 않도록 환경변수 → 시스템 프로퍼티 → `~/.aws` 프로필만 본다 (`S3Config`).
- 버킷은 퍼블릭 액세스 차단을 유지하고 CloudFront OAC 로만 읽게 한다. 앱은 `CLOUDFRONT_DOMAIN` 기반 공개 URL 을 내려준다.
- dev / prod 는 사용자(또는 버킷 prefix)를 분리하고, 키는 주기적으로 교체한다.

### 5-1. 업로드 흐름 (presigned URL)

1. 프론트 → `POST /api/images/presigned-url` (`purpose`, `contentType`, `fileSize`)
2. 앱이 `{purpose}/{uuid}.{ext}` 키로 5분짜리 PUT URL 을 서명해 준다. `Content-Type`·`Content-Length` 가 서명에 들어가므로 다른 형식·크기로 올리면 S3 가 403 으로 거부한다.
3. 프론트 → 받은 `uploadUrl` 로 S3 에 직접 `PUT` (앱 서버·nginx 를 거치지 않는다)
4. 도메인 API(후기·코스 등)는 `imageKey` 만 받고, 저장 전에 `ImageKeyValidator` 가 HeadObject 로 실제 업로드 여부·크기·형식을 확인한다.

서명은 서버 시계 기준이라 시계가 틀어지면 URL 이 바로 만료된다. Lightsail Ubuntu 는 기본으로 시간 동기화(`timedatectl` 의 `System clock synchronized: yes`)가 켜져 있으니 끄지 않는다.

### 5-2. 업로드용 IAM 정책

presigned URL 은 **서명한 IAM 사용자의 권한**으로 실행된다. 용도 디렉터리(`review/`, `course/`)에만 권한을 준다.
HeadObject 는 `s3:GetObject` 권한이 필요하고, `s3:ListBucket` 이 없으면 없는 키에도 404 대신 403 이 와서 "업로드 안 됨"과 "권한 오류"를 구분할 수 없다.

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": ["s3:PutObject", "s3:GetObject", "s3:DeleteObject"],
      "Resource": [
        "arn:aws:s3:::<IMAGE_BUCKET>/review/*",
        "arn:aws:s3:::<IMAGE_BUCKET>/course/*"
      ]
    },
    {
      "Effect": "Allow",
      "Action": "s3:ListBucket",
      "Resource": "arn:aws:s3:::<IMAGE_BUCKET>",
      "Condition": { "StringLike": { "s3:prefix": ["review/*", "course/*"] } }
    }
  ]
}
```

`s3:DeleteObject` 는 나중에 고아 파일 정리 배치를 만들 때 쓴다. 새 용도(`ImagePurpose`)를 추가하면 여기 경로도 추가한다.

### 5-3. 버킷 CORS

브라우저가 S3 로 직접 `PUT` 하므로 이미지 버킷에 CORS 가 필요하다 (S3 콘솔 → 버킷 → 권한 → CORS). `AllowedOrigins` 는 `.env` 의 `CORS_ALLOWED_ORIGINS` 와 맞춘다.

```json
[
  {
    "AllowedOrigins": ["https://<FRONT_DOMAIN>"],
    "AllowedMethods": ["PUT"],
    "AllowedHeaders": ["Content-Type"],
    "MaxAgeSeconds": 3000
  }
]
```

---

## 6. 운영 명령 모음

```bash
cd /opt/runp
docker compose ps
docker compose logs -f --tail=200 app
scripts/deploy.sh                                         # CI 와 같은 방식으로 재배포 (pull 은 로그인 필요)
IMAGE_TAG=<커밋SHA> docker compose up -d --wait app       # 특정 버전으로 되돌리기 (9-4)
docker compose exec postgres psql -U runp -d runp
docker compose exec redis redis-cli                       # REDISCLI_AUTH 로 자동 인증
docker system df && docker image prune -f                 # 디스크 정리 (볼륨은 건드리지 않음)
```
- `docker compose down -v` 는 **DB 볼륨을 지운다.** 운영 서버에서 `-v` 를 쓰지 않는다.
- 컨테이너 로그는 서비스당 10MB × 5개로 순환된다.

---

## 7. 로컬 검증

```bash
cd deploy
cp .env.local.example .env       # CHANGE_ME 를 아무 로컬용 값으로 채운다
docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --build
docker compose -f docker-compose.yml -f docker-compose.local.yml ps    # 세 서비스 (healthy)
curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8080/
docker compose -f docker-compose.yml -f docker-compose.local.yml down
```
IDE 에서 앱을 띄울 때는 `postgres redis` 만 올리고, 실행 설정에 `DB_PASSWORD`, `REDIS_PASSWORD` 를 `.env` 와 같게 넣는다.
개인 설정은 프로젝트 루트의 `config/application-local.yml` 에 두면 Spring Boot 가 자동으로 읽고, git 에서는 무시된다.

`./gradlew test` 도 같은 PostgreSQL(127.0.0.1:5432)과 `DB_PASSWORD` 환경변수가 있어야 통과한다 (임베디드 DB 를 쓰지 않음).

---

## 8. 환경변수

`필수`: 없으면 `docker compose` 가 기동을 거부한다. `기능 필수`: 해당 기능 코드가 들어오면 필요하다.

| 이름 | 용도 | 필수 | dev 예시 | prod 예시 |
|---|---|---|---|---|
| `APP_ENV` | compose 프로젝트명 `runp-<값>`, 백업 파일명 | 필수 | `dev` | `prod` |
| `IMAGE_NAME` | 앱 이미지 저장소 | 필수 | `ghcr.io/3jiseop/runp-backend` | 동일 |
| `IMAGE_TAG` | 앱 이미지 태그 | 필수 | `dev` 또는 커밋 SHA | `prod` 또는 커밋 SHA |
| `APP_MEM_LIMIT` | app 컨테이너 메모리 한도 | 선택 (768m) | `768m` | `1536m` |
| `POSTGRES_MEM_LIMIT` | postgres 메모리 한도 | 선택 (384m) | `384m` | `768m` |
| `REDIS_MEM_LIMIT` | redis 메모리 한도 | 선택 (128m) | `128m` | `256m` |
| `POSTGRES_IMAGE` | postgres 이미지 (PostGIS 필수) | 선택 (`postgis/postgis:16-3.5-alpine`) | — | — |
| `POSTGRES_MAX_CONNECTIONS` | postgres 최대 연결 수 | 선택 (30) | `20` | `30` |
| `POSTGRES_SHARED_BUFFERS` | postgres shared_buffers | 선택 (128MB) | `96MB` | `192MB` |
| `REDIS_MAXMEMORY` | redis 데이터 메모리 상한 (noeviction) | 선택 (64mb) | `64mb` | `128mb` |
| `SPRING_PROFILES_ACTIVE` | Spring 프로파일 | 필수 | `dev` | `prod` |
| `JVM_MAX_RAM_PERCENTAGE` | 힙 = 컨테이너 한도 × % | 선택 (60.0) | `60.0` | `60.0` |
| `JAVA_OPTS` | 추가 JVM 옵션 (`-Xmx` 주면 우선) | 선택 | 빈 값 | 빈 값 |
| `TOMCAT_MAX_THREADS` | Tomcat 최대 스레드 | 선택 (50) | `50` | `100` |
| `DB_NAME` | DB 이름 (app URL·postgres 초기화) | 필수 | `runp` | `runp` |
| `DB_USERNAME` | DB 사용자 | 필수 | `runp` | `runp` |
| `DB_PASSWORD` | DB 비밀번호 | 필수 (비밀) | `openssl rand -hex 24` | 동일 형식, 다른 값 |
| `DB_URL` | JDBC URL. compose 가 `DB_NAME` 으로 만들어 준다 | 자동 | — | — |
| `DB_POOL_MAX_SIZE` | Hikari 최대 풀 | 선택 (dev 5 / prod 10) | `5` | `10` |
| `DB_POOL_MIN_IDLE` | Hikari 최소 유휴 연결 | 선택 (2) | `1` | `2` |
| `REDIS_HOST` / `REDIS_PORT` | Redis 접속. compose 가 `redis` / `6379` 로 고정 | 자동 | — | — |
| `REDIS_PASSWORD` | Redis `requirepass` | 필수 (비밀) | `openssl rand -hex 24` | 동일 형식, 다른 값 |
| `JWT_SECRET` | JWT 서명 키 (32바이트 이상) | 필수 (비밀) | `openssl rand -base64 48` | 동일 형식, 다른 값 |
| `JWT_ACCESS_TOKEN_EXPIRATION` | access token 만료 (Duration) | 선택 (30m) | `30m` | `30m` |
| `JWT_REFRESH_TOKEN_EXPIRATION` | refresh token 만료 (Duration) | 선택 (14d) | `14d` | `14d` |
| `JWT_REFRESH_COOKIE_SECURE` | refresh token 쿠키를 HTTPS 에서만 보냄 | 선택 (true, local 프로필은 false) | `true` | `true` |
| `JWT_REFRESH_COOKIE_SAME_SITE` | refresh token 쿠키 SameSite. 프론트·API 가 같은 사이트면 `Lax`, 다른 도메인이면 `None` | 선택 (Lax) | `Lax` | `Lax` |
| `CORS_ALLOWED_ORIGINS` | 허용 origin (쉼표 구분) | 필수 | `https://<dev 프론트>,http://localhost:5173` | `https://<FRONT_DOMAIN>` |
| `AWS_REGION` | AWS 리전 (SDK 도 읽음) | 선택 (ap-northeast-2) | `ap-northeast-2` | `ap-northeast-2` |
| `AWS_ACCESS_KEY_ID` | 업로드용 IAM 액세스 키 | 기능 필수 (비밀) | `AKIA…` | `AKIA…` |
| `AWS_SECRET_ACCESS_KEY` | 업로드용 IAM 시크릿 키 | 기능 필수 (비밀) | — | — |
| `S3_BUCKET` | 이미지 버킷 | 기능 필수 | `runp-dev-images` 형식 | `runp-prod-images` 형식 |
| `CLOUDFRONT_DOMAIN` | 이미지 공개 URL 도메인 | 기능 필수 | `dxxxx.cloudfront.net` | 동일 형식 |
| `ORS_API_KEY` | OpenRouteService 키 (코스 직접 그리기 보행자 경로) | 기능 필수 (비밀) | dev 용 키 | prod 용 키 |
| `ORS_RATE_LIMIT_PER_MINUTE` | 회원 1명의 분당 경로 요청 상한 | 선택 (20) | `20` | `20` |
| `SIGNUP_EMAIL_VERIFICATION_ENABLED` | 아이디 회원가입 전 이메일 인증번호 확인. 프론트 `VITE_SIGNUP_EMAIL_VERIFICATION` 과 같이 켠다 | 선택 (false) | `false` (개발·시연) | `true` |
| `OAUTH_KAKAO_CLIENT_ID` | 카카오 로그인 REST API 키 (프론트 `VITE_KAKAO_REST_API_KEY` 와 같은 값, 비밀 아님) | 기능 필수 (비면 카카오 로그인 400) | dev 용 앱 키 | prod 용 앱 키 |
| `OAUTH_KAKAO_CLIENT_SECRET` | 카카오 로그인 클라이언트 시크릿 | 기능 필수 (비밀, 콘솔에서 시크릿을 끈 앱은 비움) | dev 용 시크릿 | prod 용 시크릿 |
| `OAUTH_GOOGLE_CLIENT_ID` | 구글 로그인 OAuth 클라이언트 ID (프론트와 같은 값, 비밀 아님) | 기능 필수 (비면 구글 로그인 400) | dev 용 클라이언트 ID | prod 용 클라이언트 ID |
| `ADMIN_MEMBER_IDS` | 관리자 API(민원 답변, 약관 생성·개정)를 호출할 수 있는 회원 id, 쉼표 구분 | 선택 (비면 관리자 API 403) | `1` | 운영 관리자 회원 id |
| `DISCORD_ERROR_WEBHOOK_URL` | ERROR 로그(500 등)를 보낼 Discord 웹훅. 알림 켜 둘 채널 | 선택 (비면 전송 안 함, 비밀) | dev 에러 채널 웹훅 | prod 에러 채널 웹훅 |
| `DISCORD_WARN_WEBHOOK_URL` | WARN 로그(4xx 등)를 보낼 Discord 웹훅. 알림 꺼 둘 채널 | 선택 (비면 전송 안 함, 비밀) | dev 경고 채널 웹훅 | prod 경고 채널 웹훅 |
| `BACKUP_S3_BUCKET` | 백업 버킷 | 백업 필수 | `<backup-bucket>` | `<backup-bucket>` |
| `BACKUP_S3_PREFIX` | 백업 경로 | 선택 (`postgres/<APP_ENV>`) | `postgres/dev` | `postgres/prod` |
| `BACKUP_RETENTION_DAYS` | S3 보관 일수 | 선택 (14) | `7` | `14` |
| `BACKUP_AWS_PROFILE` | 백업용 AWS CLI 프로필 | 선택 | `runp-backup` | `runp-backup` |
| `BACKUP_LOCAL_DIR` | 서버 로컬 백업 위치 | 선택 (`/var/backups/runp`) | 기본값 | 기본값 |
| `BACKUP_LOCAL_KEEP_DAYS` | 로컬 보관 일수 (0 = 업로드 후 삭제) | 선택 (3) | `2` | `3` |
| `JPA_DDL_AUTO` | local 프로파일 전용 ddl-auto (엔티티 실험 시에만 `update`) | 선택 (validate) | — | — |

`BACKUP_*` 는 백업 스크립트만 읽고 app 컨테이너에는 전달되지 않는다.

---

## 9. GitHub Actions 자동 배포

`.github/workflows/deploy.yml` 이 `dev` 푸시 → dev 서버, `main` 푸시 → main 서버로 배포한다.

| job | 하는 일 |
|---|---|
| `test` | PostgreSQL·Redis 서비스 컨테이너를 띄우고 `./gradlew build` (테스트 포함) |
| `image` | Docker 이미지를 빌드해 `ghcr.io/3jiseop/runp-backend:<커밋SHA>` 와 `:dev` / `:prod` 로 푸시 |
| `deploy` | SSH 로 `docker-compose.yml`·`scripts/` 업로드 → GHCR 로그인 → `scripts/deploy.sh` → 로그아웃 |

- `*.md`, `docs/`, `.claude/` 만 바뀐 푸시는 배포하지 않는다. 같은 브랜치의 배포는 순서대로 하나씩 돈다.
- 서버의 `docker-compose.yml` 과 `scripts/*` 는 배포마다 저장소 버전으로 바뀐다. 서버에서 직접 고치지 말고 저장소에서 고친다.
  `.env` 와 nginx 설정은 건드리지 않는다. 새 compose 파일이 `.env` 에 없는 필수 값을 요구하면 교체 전에 배포가 멈춘다.
- 서버는 `.env` 의 `IMAGE_TAG`(dev/prod) 태그를 pull 한다. 배포가 끝나면 그 이미지에 커밋 SHA 태그를 서버에서 붙여 둔다.

### 9-1. GitHub 설정

**Settings → Environments** 에서 `dev`, `prod` 를 만들고 각각에 아래 값을 넣는다 (서버마다 다른 값).

| 종류 | 이름 | 내용 | 필수 |
|---|---|---|---|
| Secret | `DEPLOY_HOST` | 서버 고정 IP (또는 SSH 접속용 도메인) | 필수 |
| Secret | `DEPLOY_USER` | SSH 사용자. docker 그룹에 속하고 `/opt/runp` 쓰기 권한이 있어야 함 (예: `ubuntu`) | 필수 |
| Secret | `DEPLOY_SSH_KEY` | 배포 전용 SSH 개인키 전체 (`-----BEGIN OPENSSH PRIVATE KEY-----` 포함) | 필수 |
| Secret | `DEPLOY_SSH_KNOWN_HOSTS` | 서버 호스트 키 한 줄 (`ssh-keyscan` 결과) | 필수 |
| Variable | `DEPLOY_PORT` | SSH 포트 | 선택 (22) |
| Variable | `DEPLOY_PATH` | 서버 compose 디렉터리 | 선택 (`/opt/runp`) |
| 자동 | `GITHUB_TOKEN` | GHCR 푸시와 서버 로그인에 사용. 따로 만들 필요 없음 | — |

- `prod` Environment 는 **Deployment branches and tags** 를 `main` 으로 제한한다. 사람 승인을 거치려면 **Required reviewers** 를 켠다.
- 앱 비밀값(DB/Redis/JWT/AWS/ORS)은 GitHub 에 넣지 않는다. 서버 `.env` 에만 둔다.
- 조직 정책으로 `GITHUB_TOKEN` 권한이 막혀 있지 않으면 **Settings → Actions → General** 은 기본값 그대로 둔다 (workflow 가 job 별 권한을 명시한다).

### 9-2. 배포용 SSH 키와 호스트 키 (내 PC에서)
```bash
# dev / prod 키를 따로 만든다
ssh-keygen -t ed25519 -N "" -C "github-actions-runp-dev" -f ./runp-deploy-dev

# 공개키를 서버 사용자에 등록
cat ./runp-deploy-dev.pub | ssh <user>@<server> 'cat >> ~/.ssh/authorized_keys'

# 호스트 키 수집. 서버에서 `ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` 로 본 지문과 같은지 대조한다
ssh-keyscan -t ed25519 <server>
```
- `runp-deploy-dev` 파일 내용은 `DEPLOY_SSH_KEY` 에, `ssh-keyscan` 출력은 `DEPLOY_SSH_KNOWN_HOSTS` 에 넣고, 내 PC 의 개인키 파일은 지운다.
- `<server>` 는 `DEPLOY_HOST` 와 같은 값으로 keyscan 한다. 포트가 22 가 아니면 `ssh-keyscan -p <port>` (항목이 `[host]:port` 형식이 된다).
- docker 그룹 사용자는 사실상 root 권한이다. 배포 키가 새면 서버 전체가 노출된 것으로 보고 키를 바로 교체한다.

### 9-3. 첫 배포 순서
1. 서버 준비: 1장, 2-1장 (`/opt/runp`, `.env` 작성).
2. 9-1, 9-2 로 Environment 값 등록.
3. `dev` 에 푸시 → Actions 탭에서 `test → image → deploy` 가 모두 통과하는지 확인. 마지막 로그에 `배포 완료: app revision=<SHA>` 가 찍힌다.
4. GitHub 프로필의 **Packages → runp-backend** 에서 이 저장소가 연결돼 있는지 확인한다 (이미지 source 라벨로 자동 연결).
   공개 저장소라면 패키지를 public 으로 바꿔도 된다. 그러면 서버에서 로그인 없이 pull 할 수 있다.
5. 3장(nginx/certbot)으로 HTTPS 를 붙인다.

### 9-4. 실패와 롤백
- `deploy.sh` 는 `docker compose up --wait` 로 healthcheck 통과까지 기다리고, 실패하면 job 이 실패한다. 이때 app 로그와 롤백 명령이 Actions 로그에 찍힌다.
- 자동 롤백은 하지 않는다. 서버에서:
  ```bash
  cd /opt/runp
  IMAGE_TAG=<이전 커밋SHA> docker compose up -d --wait app
  ```
- 서버는 최근 7일 안의 버전을 SHA 태그로 갖고 있어 로그인 없이 되돌릴 수 있다. 그보다 오래된 버전은 2-2 로 로그인한 뒤 실행한다.
- 이렇게 되돌린 상태는 다음 푸시 배포 때 다시 `.env` 의 `IMAGE_TAG`(dev/prod)로 돌아간다. 계속 고정하려면 `.env` 의 `IMAGE_TAG` 를 SHA 로 바꾼다 (그동안은 푸시해도 새 버전이 배포되지 않으니 원인을 고친 뒤 되돌린다).
