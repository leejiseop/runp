#!/usr/bin/env bash
# 서버 배포: GitHub Actions 가 SSH 로 실행한다. 수동 재배포에도 쓸 수 있다.
#
#   사용: /opt/runp/scripts/deploy.sh
#   동작: 1) docker-compose.yml.new 가 있으면 현재 .env 로 검증한 뒤 교체
#         2) docker compose pull → up -d --wait (healthcheck 통과까지 대기)
#         3) 배포한 이미지에 커밋 SHA 태그를 붙이고, 7일 지난 미사용 이미지 정리
#   이미지 태그는 .env 의 IMAGE_TAG(dev/prod)를 따른다. 특정 버전은 IMAGE_TAG=<커밋SHA> 로 덮어쓴다.
#   private 이미지를 pull 하려면 실행 전에 ghcr.io 로그인이 되어 있어야 한다 (CI 는 매번 로그인 후 로그아웃).
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_DIR="${COMPOSE_DIR:-$(dirname "$SCRIPT_DIR")}"
WAIT_TIMEOUT="${WAIT_TIMEOUT:-180}"

log() { printf '%s [deploy] %s\n' "$(date '+%F %T')" "$*"; }
die() { log "ERROR: $*" >&2; exit 1; }

cd "$COMPOSE_DIR"
[[ -f .env ]] || die ".env 가 없습니다: $COMPOSE_DIR/.env"

if [[ -f docker-compose.yml.new ]]; then
    docker compose -f docker-compose.yml.new config --quiet \
        || die "새 docker-compose.yml 검증 실패. .env 에 새로 필요한 값이 있는지 확인하세요 (기존 파일은 그대로 둠)"
    mv docker-compose.yml.new docker-compose.yml
    log "docker-compose.yml 갱신"
fi
[[ -f docker-compose.yml ]] || die "docker-compose.yml 이 없습니다"

# 실패 시 되돌릴 버전을 안내하려고 현재 app 이미지의 커밋 SHA 를 기록해 둔다.
previous=""
if cid="$(docker compose ps -q app 2>/dev/null)" && [[ -n "$cid" ]]; then
    previous="$(docker inspect --format '{{ index .Config.Labels "org.opencontainers.image.revision" }}' "$cid" 2>/dev/null || true)"
fi
on_error() {
    log "배포 실패. 최근 로그:"
    docker compose logs --tail=50 app >&2 || true
    if [[ -n "$previous" && "$previous" != "<no value>" ]]; then
        log "이전 버전으로 되돌리려면: cd $COMPOSE_DIR && IMAGE_TAG=$previous docker compose up -d app"
    fi
}
trap on_error ERR

log "이미지 pull"
docker compose pull --quiet

log "기동 (healthcheck 대기 최대 ${WAIT_TIMEOUT}s)"
docker compose up -d --remove-orphans --wait --wait-timeout "$WAIT_TIMEOUT"

cid="$(docker compose ps -q app)"
current="$(docker inspect --format '{{ index .Config.Labels "org.opencontainers.image.revision" }}' "$cid")"
log "배포 완료: app revision=${current} (이전: ${previous:-없음})"
docker compose ps

# dev/prod 태그가 다음 배포에서 다른 이미지로 옮겨가도 롤백할 수 있게, 서버에 커밋 SHA 태그를 붙여 둔다.
if [[ -n "$current" && "$current" != "<no value>" ]]; then
    ref="$(docker inspect --format '{{ .Config.Image }}' "$cid")"
    docker tag "$ref" "${ref%:*}:$current"
fi

# 컨테이너가 쓰지 않는 이미지 중 7일 지난 것만 지운다 (그 안의 버전은 로그인 없이 롤백 가능).
docker image prune -af --filter "until=168h" > /dev/null
