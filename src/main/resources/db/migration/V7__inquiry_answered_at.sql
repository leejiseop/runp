-- ============================================================
-- 민원: 답변일시, 처리 상태 이름 변경 (WAITING → PENDING, 명세와 맞춤)
-- ============================================================
ALTER TABLE inquiry ADD COLUMN answered_at timestamptz;
UPDATE inquiry SET status = 'PENDING' WHERE status = 'WAITING';
CREATE INDEX idx_inquiry_member_created ON inquiry (member_id, created_at DESC);
