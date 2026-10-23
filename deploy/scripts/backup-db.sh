#!/usr/bin/env bash
# PostgreSQL 백업: compose 의 postgres 컨테이너에서 pg_dump(custom 포맷, 압축) → S3 업로드 → 보관 기간 지난 백업 삭제.
#
#   사용: /opt/runp/scripts/backup-db.sh
#   설정: compose 디렉터리(스크립트 상위)의 .env 에서 BACKUP_* / DB_* / APP_ENV 를 읽는다.
#         같은 이름의 환경변수를 주면 .env 값보다 우선한다.
#   의존: docker, aws CLI v2, flock, GNU date
#   cron 등록·복구 절차는 deploy/README.md 참고.
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
COMPOSE_DIR="${COMPOSE_DIR:-$(dirname "$SCRIPT_DIR")}"
ENV_FILE="${ENV_FILE:-$COMPOSE_DIR/.env}"

log() { printf '%s [backup] %s\n' "$(date '+%F %T')" "$*"; }
die() { log "ERROR: $*" >&2; exit 1; }

[[ -r "$ENV_FILE" ]] || die "env 파일을 읽을 수 없습니다: $ENV_FILE"

# .env 를 source 하지 않고 필요한 키만 읽는다 (값이 셸 코드로 실행되지 않게).
env_get() {
    local key="$1" default="${2-}" line value
    line="$(grep -E "^${key}=" "$ENV_FILE" | tail -n 1 || true)"
    if [[ -z "$line" ]]; then
        printf '%s' "$default"
        return
    fi
    value="${line#*=}"
    value="${value%$'\r'}"
    value="${value%\"}"; value="${value#\"}"
    value="${value%\'}"; value="${value#\'}"
    printf '%s' "${value:-$default}"
}

APP_ENV="${APP_ENV:-$(env_get APP_ENV)}"
DB_NAME="${DB_NAME:-$(env_get DB_NAME)}"
DB_USERNAME="${DB_USERNAME:-$(env_get DB_USERNAME)}"
BACKUP_S3_BUCKET="${BACKUP_S3_BUCKET:-$(env_get BACKUP_S3_BUCKET)}"
BACKUP_S3_PREFIX="${BACKUP_S3_PREFIX:-$(env_get BACKUP_S3_PREFIX "postgres/$APP_ENV")}"
BACKUP_RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-$(env_get BACKUP_RETENTION_DAYS 14)}"
BACKUP_AWS_PROFILE="${BACKUP_AWS_PROFILE:-$(env_get BACKUP_AWS_PROFILE)}"
BACKUP_LOCAL_DIR="${BACKUP_LOCAL_DIR:-$(env_get BACKUP_LOCAL_DIR /var/backups/runp)}"
BACKUP_LOCAL_KEEP_DAYS="${BACKUP_LOCAL_KEEP_DAYS:-$(env_get BACKUP_LOCAL_KEEP_DAYS 3)}"

[[ -n "$APP_ENV" ]] || die "APP_ENV 가 비어 있습니다"
[[ -n "$DB_NAME" && -n "$DB_USERNAME" ]] || die "DB_NAME / DB_USERNAME 이 비어 있습니다"
[[ -n "$BACKUP_S3_BUCKET" && "$BACKUP_S3_BUCKET" != "CHANGE_ME" ]] || die "BACKUP_S3_BUCKET 을 설정하세요"
[[ "$BACKUP_RETENTION_DAYS" =~ ^[0-9]+$ && "$BACKUP_RETENTION_DAYS" -ge 1 ]] \
    || die "BACKUP_RETENTION_DAYS 는 1 이상의 정수여야 합니다: $BACKUP_RETENTION_DAYS"
[[ "$BACKUP_LOCAL_KEEP_DAYS" =~ ^[0-9]+$ ]] || die "BACKUP_LOCAL_KEEP_DAYS 는 0 이상의 정수여야 합니다"
BACKUP_S3_PREFIX="${BACKUP_S3_PREFIX%/}"

AWS_ARGS=()
[[ -n "$BACKUP_AWS_PROFILE" ]] && AWS_ARGS+=(--profile "$BACKUP_AWS_PROFILE")

umask 077
mkdir -p "$BACKUP_LOCAL_DIR"

# 동시에 두 번 돌지 않게 잠근다.
exec 9>"$BACKUP_LOCAL_DIR/.backup.lock"
flock -n 9 || die "다른 백업이 실행 중입니다"

# compose 라벨로 컨테이너를 찾는다 (프로젝트명: runp-<APP_ENV>).
PROJECT="runp-$APP_ENV"
CID="$(docker ps -q \
    --filter "label=com.docker.compose.project=$PROJECT" \
    --filter "label=com.docker.compose.service=postgres" | head -n 1)"
[[ -n "$CID" ]] || die "실행 중인 postgres 컨테이너가 없습니다 (project=$PROJECT)"

TS="$(date '+%Y%m%dT%H%M%S')"
NAME="runp-${APP_ENV}-${DB_NAME}-${TS}.dump"
FILE="$BACKUP_LOCAL_DIR/$NAME"

log "pg_dump 시작: project=$PROJECT db=$DB_NAME → $FILE"
docker exec "$CID" pg_dump -U "$DB_USERNAME" -d "$DB_NAME" --format=custom --compress=6 > "$FILE.partial" \
    || { rm -f "$FILE.partial"; die "pg_dump 실패"; }
mv "$FILE.partial" "$FILE"

# 아카이브 목차를 읽어 깨진 덤프가 아닌지 확인한다.
docker exec -i "$CID" pg_restore --list < "$FILE" > /dev/null || die "덤프 검증 실패: $FILE"
log "덤프 완료: $(du -h "$FILE" | cut -f1)"

DEST="s3://$BACKUP_S3_BUCKET/$BACKUP_S3_PREFIX/$NAME"
aws "${AWS_ARGS[@]}" s3 cp "$FILE" "$DEST" --only-show-errors || die "S3 업로드 실패 (로컬 파일은 남겨 둠): $FILE"
log "업로드 완료: $DEST"

# S3: 보관 기간이 지난 백업 삭제
CUTOFF_EPOCH="$(date -u -d "-${BACKUP_RETENTION_DAYS} days" +%s)"
LISTING="$(aws "${AWS_ARGS[@]}" s3api list-objects-v2 \
    --bucket "$BACKUP_S3_BUCKET" --prefix "$BACKUP_S3_PREFIX/" \
    --query 'Contents[].[Key,LastModified]' --output text)" || die "S3 목록 조회 실패"
deleted=0
while IFS=$'\t' read -r key modified; do
    [[ -z "$key" || "$key" == "None" ]] && continue
    [[ "$key" == "$BACKUP_S3_PREFIX/"*.dump ]] || continue
    if (( $(date -u -d "$modified" +%s) < CUTOFF_EPOCH )); then
        aws "${AWS_ARGS[@]}" s3 rm "s3://$BACKUP_S3_BUCKET/$key" --only-show-errors
        log "만료 백업 삭제: $key"
        deleted=$((deleted + 1))
    fi
done <<< "$LISTING"
log "S3 정리 완료: ${deleted}건 삭제 (보관 ${BACKUP_RETENTION_DAYS}일)"

# 로컬: 최근 BACKUP_LOCAL_KEEP_DAYS 일치만 남긴다 (0 이면 방금 올린 파일도 지운다).
if [[ "$BACKUP_LOCAL_KEEP_DAYS" -eq 0 ]]; then
    rm -f "$FILE"
else
    find "$BACKUP_LOCAL_DIR" -maxdepth 1 -name 'runp-*.dump' -mtime +"$BACKUP_LOCAL_KEEP_DAYS" -delete
fi
log "백업 종료"
