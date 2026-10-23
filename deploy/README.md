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

이미지는 CI가 빌드해서 GHCR에 올리고, 서버에서는 `pull`만 한다(서버에서 빌드하지 않음).

### 이 디렉터리의 파일

| 파일 | 서버 위치 | 설명 |
|---|---|---|
| `docker-compose.yml` | `/opt/runp/docker-compose.yml` | app / postgres / redis 정의 |
| `.env.dev.example`, `.env.prod.example` | `/opt/runp/.env` 로 복사 | 환경별 값 템플릿 (실제 `.env` 는 커밋 금지) |
| `scripts/backup-db.sh` | `/opt/runp/scripts/backup-db.sh` | pg_dump → S3 업로드 → 보관 기간 정리 |
| `nginx/runp-api-http.conf.template` | `/etc/nginx/sites-available/` | 80: ACME 인증 + HTTPS 리다이렉트 |
| `nginx/runp-api-https.conf.template` | `/etc/nginx/sites-available/` | 443: TLS + 프록시 |
| `nginx/runp-proxy.conf` | `/etc/nginx/snippets/` | 프록시 헤더·타임아웃 공통 설정 |
| `docker-compose.local.yml`, `.env.local.example` | (로컬 전용) | 로컬에서 소스 빌드 + DB/Redis 포트를 127.0.0.1 로 노출 |

---

## 1. 서버 최초 준비 (Ubuntu 24.04 LTS 기준)

### 1-1. Lightsail 콘솔
- **고정 IP(Static IP)** 를 인스턴스에 붙이고, DNS A 레코드(`API_DOMAIN` 또는 `DEV_API_DOMAIN`)를 그 IP로 지정한다.
- **방화벽(Networking 탭)**: `22`(가능하면 내 IP로 제한), `80`, `443` 만 연다. `8080`·`5432`·`6379` 는 열지 않는다.
  compose 는 app 을 `127.0.0.1:8080` 에만 바인딩하고 postgres/redis 는 포트를 publish 하지 않는다.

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
# 로컬에서: scp deploy/docker-compose.yml deploy/.env.prod.example <server>:/opt/runp/
#           scp deploy/scripts/backup-db.sh <server>:/opt/runp/scripts/
#           scp -r deploy/nginx <server>:/opt/runp/
cd /opt/runp
cp .env.prod.example .env        # dev 서버는 .env.dev.example
chmod 600 .env
chmod +x scripts/backup-db.sh

# 비밀값 생성 예시 (출력값을 .env 의 CHANGE_ME 자리에 넣는다)
openssl rand -hex 24      # DB_PASSWORD, REDIS_PASSWORD
openssl rand -base64 48   # JWT_SECRET
```
- dev 와 prod 는 서로 다른 비밀값을 쓴다.
- 비밀번호는 영숫자만 쓴다 (`$`, `#`, 따옴표가 들어가면 compose/.env 해석이 꼬인다).

### 2-2. GHCR 로그인 (이미지가 private 인 경우)
`read:packages` 권한만 있는 토큰으로 로그인한다. GitHub Actions 배포 단계에서 로그인을 처리하면 이 단계는 생략할 수 있다.
```bash
echo "<GHCR_TOKEN>" | docker login ghcr.io -u <github-username> --password-stdin
```

### 2-3. 기동·확인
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

> **스키마**: dev/prod 는 `ddl-auto: validate` 라서 테이블이 엔티티와 다르면 앱이 기동하지 않는다.
> 마이그레이션 도구가 정해지기 전까지는 엔티티 변경 시 DDL 을 사람이 먼저 적용해야 한다.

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

- 권한은 이미지 버킷의 업로드 경로에만: `s3:PutObject`, `s3:DeleteObject` (필요 시 `s3:GetObject`) on `arn:aws:s3:::<IMAGE_BUCKET>/<prefix>/*`.
- 버킷은 퍼블릭 액세스 차단을 유지하고 CloudFront OAC 로만 읽게 한다. 앱은 `CLOUDFRONT_DOMAIN` 기반 공개 URL 을 내려준다.
- dev / prod 는 사용자(또는 버킷 prefix)를 분리하고, 키는 주기적으로 교체한다.

---

## 6. 운영 명령 모음

```bash
cd /opt/runp
docker compose ps
docker compose logs -f --tail=200 app
docker compose pull app && docker compose up -d app      # 앱만 갱신
IMAGE_TAG=<커밋SHA> docker compose up -d app              # 특정 버전으로 되돌리기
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
| `POSTGRES_IMAGE` | postgres 이미지 | 선택 (`postgres:16.15-alpine`) | — | — |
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
| `CORS_ALLOWED_ORIGINS` | 허용 origin (쉼표 구분) | 필수 | `https://<dev 프론트>,http://localhost:5173` | `https://<FRONT_DOMAIN>` |
| `AWS_REGION` | AWS 리전 (SDK 도 읽음) | 선택 (ap-northeast-2) | `ap-northeast-2` | `ap-northeast-2` |
| `AWS_ACCESS_KEY_ID` | 업로드용 IAM 액세스 키 | 기능 필수 (비밀) | `AKIA…` | `AKIA…` |
| `AWS_SECRET_ACCESS_KEY` | 업로드용 IAM 시크릿 키 | 기능 필수 (비밀) | — | — |
| `S3_BUCKET` | 이미지 버킷 | 기능 필수 | `runp-dev-images` 형식 | `runp-prod-images` 형식 |
| `CLOUDFRONT_DOMAIN` | 이미지 공개 URL 도메인 | 기능 필수 | `dxxxx.cloudfront.net` | 동일 형식 |
| `BACKUP_S3_BUCKET` | 백업 버킷 | 백업 필수 | `<backup-bucket>` | `<backup-bucket>` |
| `BACKUP_S3_PREFIX` | 백업 경로 | 선택 (`postgres/<APP_ENV>`) | `postgres/dev` | `postgres/prod` |
| `BACKUP_RETENTION_DAYS` | S3 보관 일수 | 선택 (14) | `7` | `14` |
| `BACKUP_AWS_PROFILE` | 백업용 AWS CLI 프로필 | 선택 | `runp-backup` | `runp-backup` |
| `BACKUP_LOCAL_DIR` | 서버 로컬 백업 위치 | 선택 (`/var/backups/runp`) | 기본값 | 기본값 |
| `BACKUP_LOCAL_KEEP_DAYS` | 로컬 보관 일수 (0 = 업로드 후 삭제) | 선택 (3) | `2` | `3` |
| `JPA_DDL_AUTO` | local 프로파일 전용 ddl-auto | 선택 (update) | — | — |

`BACKUP_*` 는 백업 스크립트만 읽고 app 컨테이너에는 전달되지 않는다.
