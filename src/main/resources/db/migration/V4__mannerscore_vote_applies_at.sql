-- ============================================================
-- 매너 평가: 점수에 반영되는 시각(applies_at) 추가
-- 명세: 투표 익명성을 위해 받은 평가는 1~3일 뒤 랜덤하게 반영한다.
-- 평가를 저장할 때 created_at + 랜덤 1~2일을 넣고, 매일 새벽 4시 배치가 applies_at 이 지난 평가만 센다.
-- (applies_at 뒤 첫 새벽 4시에 반영되므로 실제로는 평가 후 약 1~3일)
-- ============================================================
ALTER TABLE mannerscore_vote ADD COLUMN applies_at timestamptz;

-- 이미 있는 평가에도 1~2일 사이 랜덤한 반영 시각을 넣는다
UPDATE mannerscore_vote
SET applies_at = COALESCE(created_at, now()) + INTERVAL '1 day' + random() * INTERVAL '1 day'
WHERE applies_at IS NULL;

ALTER TABLE mannerscore_vote ALTER COLUMN applies_at SET NOT NULL;

-- 배치에서 "방금 반영 시각이 된 평가를 받은 회원"을 찾을 때 쓴다
CREATE INDEX idx_mannerscore_vote_applies_at ON mannerscore_vote (applies_at);
