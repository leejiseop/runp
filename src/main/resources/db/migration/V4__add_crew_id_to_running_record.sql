-- V4: 러닝 기록을 모임에 연결한다.
--   * 혼자 뛰어도 모임을 하나 만들기로 했지만, GPS 코스 등록·기존 코스 완주 기록은 아직 모임 없이 저장하므로 crew_id 는 우선 NULL 을 허용한다
--     TODO: GpsCourseService(parksy551188)가 방 기반으로 바뀌면 NOT NULL 마이그레이션 추가
--   * 한 모임에서 회원 1명은 러닝 기록 1개만 가진다 (중복 시작 방지). crew_id 가 NULL 인 행끼리는 겹치지 않는다

ALTER TABLE running_record ADD COLUMN crew_id bigint;
ALTER TABLE running_record
    ADD CONSTRAINT fk_running_record_crew FOREIGN KEY (crew_id) REFERENCES crew (crew_id);

CREATE UNIQUE INDEX uk_running_record_crew_member ON running_record (crew_id, member_id) WHERE deleted_at IS NULL;
