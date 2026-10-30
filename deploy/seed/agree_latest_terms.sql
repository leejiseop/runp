-- 로컬/dev 용: 탈퇴하지 않은 모든 회원이 약관별 최신 개정본에 동의한 상태로 만든다 (Flyway 와 무관하게 수동 실행)
--   * prod 에서는 실행하지 않는다. 실제 회원의 동의는 회원가입·약관 동의 API 로만 남긴다.
--   * 새 약관 개정본을 등록한 뒤(docs/postman/runp-terms.postman_collection.json) 실행한다.
--     실행 시점의 최신 개정본(약관별 id 가 가장 큰 개정본, TermsRevisionRepository.findLatestRevisions 와 같은 기준)에 동의한다.
--   * 개인정보 처리방침(PRIVACY_POLICY)은 동의 항목이 아니라 안내 문서라 넣지 않는다 (내 약관 동의 내역에도 나오지 않음).
--   * 이미 동의 중(철회하지 않음)인 개정본은 건너뛴다 → 몇 번이든 다시 실행해도 된다.
--   * 이전 개정본의 동의 이력은 그대로 둔다 (API 와 같은 방식).
--
-- 실행:
--   psql -v ON_ERROR_STOP=1 -h localhost -U runp -d runp -f deploy/seed/agree_latest_terms.sql
--   (로컬 compose) docker exec -i runp-local-postgres-1 psql -v ON_ERROR_STOP=1 -U runp -d runp < deploy/seed/agree_latest_terms.sql

BEGIN;

WITH latest AS (
    SELECT r.terms_revision_id, t.type, r.version
      FROM terms_revision r
      JOIN terms t ON t.terms_id = r.terms_id
     WHERE r.deleted_at IS NULL
       AND t.deleted_at IS NULL
       AND t.type <> 'PRIVACY_POLICY'
       AND r.terms_revision_id = (
           SELECT max(r2.terms_revision_id)
             FROM terms_revision r2
            WHERE r2.terms_id = t.terms_id
              AND r2.deleted_at IS NULL
       )
)
INSERT INTO member_terms (member_id, terms_revision_id, agreed_at, created_at, updated_at)
SELECT m.member_id, l.terms_revision_id, now(), now(), now()
  FROM member m
 CROSS JOIN latest l
 WHERE m.deleted_at IS NULL
ON CONFLICT (member_id, terms_revision_id) WHERE revoked_at IS NULL AND deleted_at IS NULL DO NOTHING;

-- 결과: 회원별로 최신 개정본에 동의 중인 약관
SELECT m.member_id,
       m.login_id,
       string_agg(t.type || ' ' || r.version, ', ' ORDER BY t.terms_id) AS agreed_latest
  FROM member m
  JOIN member_terms mt ON mt.member_id = m.member_id AND mt.revoked_at IS NULL AND mt.deleted_at IS NULL
  JOIN terms_revision r ON r.terms_revision_id = mt.terms_revision_id
  JOIN terms t ON t.terms_id = r.terms_id
 WHERE m.deleted_at IS NULL
   AND t.type <> 'PRIVACY_POLICY'
   AND r.terms_revision_id = (SELECT max(r2.terms_revision_id) FROM terms_revision r2 WHERE r2.terms_id = t.terms_id AND r2.deleted_at IS NULL)
 GROUP BY m.member_id, m.login_id
 ORDER BY m.member_id;

COMMIT;
