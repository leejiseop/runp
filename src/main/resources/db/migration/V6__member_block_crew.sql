-- ============================================================
-- 차단 목록에 "함께 뛴 코스·날짜·당시 닉네임"을 보여주기 위해, 어느 모임에서 차단했는지 저장한다.
-- crew_id : 차단한 모임. 닉네임은 모임마다 랜덤이라 crew_participant(crew_id, blocked_id)의 random_nickname 으로 찾는다.
-- 이미 있는 차단 내역과 모임 밖에서 한 차단을 위해 NULL 을 허용한다 (화면에서는 "모임 정보 없음"으로 보여준다).
-- ============================================================
ALTER TABLE member_block ADD COLUMN crew_id bigint;
ALTER TABLE member_block
    ADD CONSTRAINT fk_member_block_crew FOREIGN KEY (crew_id) REFERENCES crew (crew_id);
