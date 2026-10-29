-- ============================================================
-- 약관
-- terms.type 은 약관 종류당 하나. 동시 생성 요청은 서비스의 존재 확인만으로 막지 못해 unique 로 막는다 (위반 시 409).
-- (terms_id, version) 도 같은 이유로 unique.
-- ============================================================
CREATE UNIQUE INDEX uk_terms_type ON terms (type) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uk_terms_revision_terms_version ON terms_revision (terms_id, version) WHERE deleted_at IS NULL;

-- 동의를 철회한 뒤 다시 동의하면 새 행을 추가해 이력을 남긴다.
-- 그래서 "철회하지 않은 동의는 (member_id, terms_revision_id)당 하나"만 막는다.
DROP INDEX uk_member_terms_member_revision;
CREATE UNIQUE INDEX uk_member_terms_active ON member_terms (member_id, terms_revision_id)
    WHERE revoked_at IS NULL AND deleted_at IS NULL;
CREATE INDEX idx_member_terms_member ON member_terms (member_id);
