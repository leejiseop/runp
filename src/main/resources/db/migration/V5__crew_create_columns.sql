-- ============================================================
-- 모임 개설에 필요한 컬럼 추가 (ERD CREW)
-- nickname_list : 모임마다 쓰는 랜덤 닉네임 목록. 첫 번째 값은 방장 닉네임, 나머지는 참가 순서대로 부여
-- confirm_minute: 참가확정시간(분). 기본 30분, 5분 단위, 최소 5분
-- start_point / end_point: 모임 출발지·도착지. 코스 위에서 방장이 정한 위치
-- 동일 코스·동일 출발 시간 모임 수 확인(최대 3개)을 위해 (course_id, start_at) 인덱스를 추가한다.
-- ============================================================
ALTER TABLE crew ADD COLUMN nickname_list varchar(30)[];
ALTER TABLE crew ADD COLUMN confirm_minute integer NOT NULL DEFAULT 30;
ALTER TABLE crew ADD COLUMN start_point geometry(Point, 4326);
ALTER TABLE crew ADD COLUMN end_point geometry(Point, 4326);

-- 이미 있는 모임은 코스의 출발지·도착지로 채운 뒤 NOT NULL 을 건다
UPDATE crew c
SET start_point = co.start_point,
    end_point   = co.end_point
FROM course co
WHERE co.course_id = c.course_id;

ALTER TABLE crew ALTER COLUMN start_point SET NOT NULL;
ALTER TABLE crew ALTER COLUMN end_point SET NOT NULL;

CREATE INDEX idx_crew_course_start_at ON crew (course_id, start_at) WHERE deleted_at IS NULL;
