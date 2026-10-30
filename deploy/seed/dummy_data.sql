-- 로컬/dev 용 더미 데이터 (Flyway 와 무관하게 수동 실행)
--   * prod 에서는 절대 실행하지 않는다. 맨 위 TRUNCATE 가 location 을 제외한 모든 데이터를 지운다.
--   * 몇 번이든 다시 실행해도 같은 결과가 나온다.
--   * location(자치구 경계)은 Flyway 마이그레이션이 채운다고 가정하고 건드리지 않는다.
--     코스가 쓰는 자치구가 location 에 없으면 아무것도 바꾸지 않고 실패한다.
--   * 비밀번호는 평문 'password1234!' (PasswordEncoder 도입 시 해시로 바꿔야 함)
--
-- 실행:
--   psql -v ON_ERROR_STOP=1 -h localhost -U runp -d runp -f deploy/seed/dummy_data.sql
--   (서버) docker compose exec -T postgres psql -v ON_ERROR_STOP=1 -U runp -d runp < seed/dummy_data.sql

BEGIN;

TRUNCATE TABLE
    member, member_block, tag,
    course, course_like, course_tag,
    running_record, review, review_tag,
    crew, crew_participant, crew_comment,
    mannerscore, mannerscore_vote,
    terms, terms_revision, member_terms,
    inquiry, notice, faq, guide
RESTART IDENTITY CASCADE;

-- ============================================================
-- 자치구 → location_id 매핑 (name / sigungu 중 어느 쪽에 구 이름이 들어 있어도 찾는다)
-- ============================================================
CREATE TEMP TABLE seed_district ON COMMIT DROP AS
SELECT d.gu,
       (SELECT l.location_id
          FROM location l
         WHERE l.deleted_at IS NULL
           AND (l.name = d.gu OR l.sigungu = d.gu OR l.name LIKE '% ' || d.gu)
         ORDER BY l.location_id
         LIMIT 1) AS location_id
  FROM (VALUES ('영등포구'), ('마포구'), ('송파구'), ('성동구'), ('서초구'), ('중구'), ('용산구'),
               ('종로구'), ('강남구'), ('광진구'), ('은평구'), ('노원구'), ('양천구'), ('구로구')) d(gu);

DO $$
DECLARE
    missing text;
BEGIN
    SELECT string_agg(gu, ', ') INTO missing FROM seed_district WHERE location_id IS NULL;
    IF missing IS NOT NULL THEN
        RAISE EXCEPTION 'location 테이블에 자치구가 없습니다: %. 자치구 경계 마이그레이션을 먼저 적용하세요.', missing;
    END IF;
END $$;

-- ============================================================
-- 회원 (runner01 ~ runner10)
-- ============================================================
INSERT INTO member (member_id, login_id, password, email, phone, created_at, updated_at)
SELECT i,
       'runner' || lpad(i::text, 2, '0'),
       'password1234!',
       'runner' || lpad(i::text, 2, '0') || '@example.com',
       '010-0000-' || lpad(i::text, 4, '0'),
       now() - make_interval(days => 100 - i * 5),
       now() - make_interval(days => 100 - i * 5)
  FROM generate_series(1, 10) i;

INSERT INTO member_block (blocker_id, blocked_id, created_at, updated_at) VALUES
    (3, 8,  now() - interval '5 days', now() - interval '5 days'),
    (7, 10, now() - interval '2 days', now() - interval '2 days');

-- ============================================================
-- 태그
-- ============================================================
INSERT INTO tag (tag_id, name, category, created_at, updated_at) VALUES
    (1,  '평지',     'TERRAIN',  now() - interval '120 days', now() - interval '120 days'),
    (2,  '언덕',     'TERRAIN',  now() - interval '120 days', now() - interval '120 days'),
    (3,  '계단많음', 'TERRAIN',  now() - interval '120 days', now() - interval '120 days'),
    (4,  '우레탄',   'SURFACE',  now() - interval '120 days', now() - interval '120 days'),
    (5,  '아스팔트', 'SURFACE',  now() - interval '120 days', now() - interval '120 days'),
    (6,  '흙길',     'SURFACE',  now() - interval '120 days', now() - interval '120 days'),
    (7,  '화장실있음', 'RESTROOM', now() - interval '120 days', now() - interval '120 days'),
    (8,  '화장실없음', 'RESTROOM', now() - interval '120 days', now() - interval '120 days'),
    (9,  '야경맛집', 'ETC',      now() - interval '120 days', now() - interval '120 days'),
    (10, '그늘많음', 'ETC',      now() - interval '120 days', now() - interval '120 days'),
    (11, '반려견동반', 'ETC',    now() - interval '120 days', now() - interval '120 days'),
    (12, '초보추천', 'ETC',      now() - interval '120 days', now() - interval '120 days');

-- ============================================================
-- 코스 (경로는 실제 장소 근처의 근사 좌표, 경도 위도 순)
--   distance_meters / start_point / end_point 는 path 에서 계산한다.
--   like_count / review_count / completion_count 는 맨 아래에서 실제 행 수로 맞춘다.
-- ============================================================
INSERT INTO course (course_id, member_id, location_id, location_id2, name, description, photo_url, thumbnail_url,
                    source_type, course_type, distance_meters, path, start_point, end_point, created_at, updated_at)
SELECT v.id, v.member_id, d1.location_id, d2.location_id, v.name, v.description, NULL,
       'https://picsum.photos/seed/runp-course-' || v.id || '/600/400',
       v.source_type, v.course_type,
       round(ST_Length(g.path::geography))::int,
       g.path, ST_StartPoint(g.path), ST_EndPoint(g.path),
       now() - make_interval(days => v.days_ago),
       now() - make_interval(days => v.days_ago)
  FROM (VALUES
    (1,  1, '영등포구', NULL,     '여의도 한강공원 한 바퀴', '여의도 둘레를 도는 평지 순환 코스. 야경이 좋아요.', 'GPS', 'LOOP',
         'LINESTRING(126.9200 37.5340, 126.9330 37.5285, 126.9450 37.5240, 126.9400 37.5210, 126.9270 37.5260, 126.9170 37.5310, 126.9200 37.5340)', 70),
    (2,  2, '마포구',   NULL,     '망원 한강공원 강변길', '망원 한강공원에서 당산철교 방향으로 달리는 코스.', 'GPS', 'ONE_WAY',
         'LINESTRING(126.8960 37.5560, 126.9050 37.5490, 126.9130 37.5440, 126.9200 37.5400)', 65),
    (3,  3, '송파구',   NULL,     '석촌호수 순환', '석촌호수 산책로를 한 바퀴 도는 짧은 코스.', 'GPS', 'LOOP',
         'LINESTRING(127.0985 37.5095, 127.1030 37.5110, 127.1060 37.5085, 127.1040 37.5065, 127.0995 37.5070, 127.0985 37.5095)', 60),
    (4,  3, '송파구',   NULL,     '올림픽공원 둘레길', '완만한 언덕이 섞인 공원 둘레 코스.', 'DRAW', 'LOOP',
         'LINESTRING(127.1180 37.5210, 127.1260 37.5225, 127.1300 37.5170, 127.1240 37.5130, 127.1170 37.5150, 127.1180 37.5210)', 58),
    (5,  4, '성동구',   NULL,     '서울숲 숲길 러닝', '나무 그늘이 많은 서울숲 순환 코스.', 'GPS', 'LOOP',
         'LINESTRING(127.0375 37.5445, 127.0430 37.5465, 127.0460 37.5430, 127.0415 37.5405, 127.0370 37.5420, 127.0375 37.5445)', 55),
    (6,  1, '서초구',   NULL,     '반포 한강공원 분수길', '반포대교 달빛무지개분수를 지나는 강변 코스.', 'DRAW', 'ONE_WAY',
         'LINESTRING(126.9930 37.5120, 126.9970 37.5110, 127.0030 37.5100, 127.0100 37.5110)', 50),
    (7,  5, '중구',     '용산구', '남산 북측순환로', '오르막이 있는 남산 순환로 일부 구간.', 'GPS', 'ONE_WAY',
         'LINESTRING(126.9870 37.5560, 126.9900 37.5530, 126.9940 37.5510, 126.9970 37.5490)', 45),
    (8,  5, '종로구',   '중구',   '청계천 따라 달리기', '청계광장에서 동쪽으로 청계천을 따라가는 코스.', 'DRAW', 'ONE_WAY',
         'LINESTRING(126.9780 37.5695, 126.9870 37.5690, 126.9980 37.5687, 127.0080 37.5695, 127.0200 37.5710)', 40),
    (9,  6, '강남구',   '서초구', '양재천 평지 코스', '양재천 산책로를 따라가는 평지 장거리 코스.', 'GPS', 'ONE_WAY',
         'LINESTRING(127.0380 37.4840, 127.0480 37.4830, 127.0580 37.4855, 127.0680 37.4880)', 35),
    (10, 4, '광진구',   NULL,     '뚝섬 한강공원 강변길', '뚝섬유원지역에서 바로 시작하는 강변 코스.', 'DRAW', 'ONE_WAY',
         'LINESTRING(127.0640 37.5300, 127.0700 37.5290, 127.0760 37.5300, 127.0820 37.5320)', 30),
    (11, 2, '은평구',   '마포구', '불광천 하천길', '불광천을 따라 월드컵공원 방향으로 내려가는 코스.', 'GPS', 'ONE_WAY',
         'LINESTRING(126.9200 37.6050, 126.9150 37.5950, 126.9080 37.5850, 126.9000 37.5750)', 25),
    (12, 6, '노원구',   NULL,     '중랑천 둔치길', '중랑천 자전거길 옆 보행로를 따라가는 코스.', 'GPS', 'ONE_WAY',
         'LINESTRING(127.0560 37.6550, 127.0580 37.6450, 127.0600 37.6350, 127.0640 37.6250)', 20),
    (13, 2, '마포구',   NULL,     '경의선숲길 연남동 구간', '홍대입구역에서 가좌 방향으로 가는 숲길.', 'DRAW', 'ONE_WAY',
         'LINESTRING(126.9245 37.5575, 126.9220 37.5605, 126.9190 37.5635, 126.9150 37.5665)', 15),
    (14, 1, '양천구',   '구로구', '안양천 장거리 코스', '안양천 둔치를 따라 남쪽으로 달리는 코스.', 'GPS', 'ONE_WAY',
         'LINESTRING(126.8800 37.5350, 126.8810 37.5250, 126.8830 37.5150, 126.8850 37.5050)', 10),
    (15, 3, '마포구',   NULL,     '하늘공원 억새길', '하늘공원 정상 둘레를 도는 코스. 계단 구간 주의.', 'DRAW', 'LOOP',
         'LINESTRING(126.8850 37.5680, 126.8900 37.5700, 126.8930 37.5670, 126.8890 37.5645, 126.8850 37.5680)', 5)
  ) v(id, member_id, gu1, gu2, name, description, source_type, course_type, wkt, days_ago)
 CROSS JOIN LATERAL (SELECT ST_GeomFromText(v.wkt, 4326) AS path) g
  JOIN seed_district d1 ON d1.gu = v.gu1
  LEFT JOIN seed_district d2 ON d2.gu = v.gu2;

INSERT INTO course_tag (course_id, tag_id) VALUES
    (1, 1), (1, 5), (1, 7), (1, 9),
    (2, 1), (2, 5), (2, 7),
    (3, 1), (3, 4), (3, 7), (3, 12),
    (4, 2), (4, 5), (4, 7),
    (5, 6), (5, 10), (5, 11),
    (6, 1), (6, 5), (6, 9),
    (7, 2), (7, 3), (7, 5),
    (8, 1), (8, 5), (8, 8),
    (9, 1), (9, 6), (9, 10),
    (10, 1), (10, 5), (10, 7),
    (11, 1), (11, 5), (11, 8),
    (12, 1), (12, 5), (12, 7),
    (13, 1), (13, 4), (13, 12),
    (14, 1), (14, 5), (14, 7),
    (15, 3), (15, 6), (15, 8);

-- 본인 코스를 제외하고 일정 규칙으로 좋아요 (코스당 1~3개 정도)
INSERT INTO course_like (course_id, member_id, created_at, updated_at)
SELECT c.course_id, m.member_id,
       c.created_at + make_interval(days => m.member_id::int),
       c.created_at + make_interval(days => m.member_id::int)
  FROM course c
  JOIN member m ON m.member_id <> c.member_id
 WHERE (c.course_id * 7 + m.member_id * 3) % 5 = 0
   AND c.created_at + make_interval(days => m.member_id::int) < now();

-- ============================================================
-- 후기
-- ============================================================
INSERT INTO review (review_id, course_id, member_id, content, image_url, created_at, updated_at)
SELECT v.id, v.course_id, v.member_id, v.content, v.image_url,
       now() - make_interval(days => v.days_ago), now() - make_interval(days => v.days_ago)
  FROM (VALUES
    (1,  1,  4,  '야경이 정말 예뻐요. 평지라 페이스 유지하기 좋습니다.', 'https://picsum.photos/seed/runp-review-1/600/600', 60),
    (2,  1,  7,  '주말 저녁엔 사람이 많아서 조금 피해 다녀야 해요.', NULL, 40),
    (3,  2,  1,  '망원 쪽 편의점이 가까워서 물 사기 편해요.', NULL, 55),
    (4,  3,  5,  '호수 한 바퀴 돌기 딱 좋은 거리. 초보에게 추천!', 'https://picsum.photos/seed/runp-review-4/600/600', 50),
    (5,  3,  8,  '벚꽃 시즌엔 사람이 너무 많아요. 새벽 러닝 추천합니다.', NULL, 30),
    (6,  4,  1,  '언덕이 조금 있어서 인터벌 훈련하기 좋아요.', NULL, 48),
    (7,  4,  9,  '공원 안이 넓어서 차 걱정 없이 달릴 수 있어요.', NULL, 25),
    (8,  5,  2,  '나무가 많아 여름에도 그늘져서 시원해요.', NULL, 45),
    (9,  5,  10, '흙길 구간이 있어서 무릎이 덜 아파요.', NULL, 12),
    (10, 6,  3,  '반포대교 분수 쇼 시간 맞춰 뛰면 최고예요.', NULL, 42),
    (11, 7,  1,  '오르막이 꽤 있어요. 체력 훈련용으로 강추.', NULL, 38),
    (12, 7,  6,  '남산타워 보면서 달리는 맛이 있습니다.', NULL, 20),
    (13, 8,  4,  '도심 한가운데라 출퇴근 러닝하기 좋아요.', NULL, 33),
    (14, 9,  7,  '양재천 따라 쭉 평지라 기록 단축하기 좋아요.', NULL, 28),
    (15, 10, 8,  '뚝섬유원지역에서 바로 접근 가능해서 편해요.', NULL, 22),
    (16, 11, 3,  '하천 따라 달리는 길이 생각보다 길고 쾌적해요.', NULL, 18),
    (17, 12, 9,  '자전거가 많으니 보행로 쪽으로 달리세요.', NULL, 14),
    (18, 13, 5,  '카페 구경하면서 가볍게 뛰기 좋은 코스.', NULL, 10),
    (19, 14, 10, '화장실이 중간중간 있어서 장거리에 좋아요.', NULL, 6),
    (20, 15, 6,  '억새 시즌에 꼭 가보세요. 계단 구간 주의!', NULL, 2)
  ) v(id, course_id, member_id, content, image_url, days_ago);

INSERT INTO review_tag (review_id, tag_id) VALUES
    (1, 1), (1, 9), (2, 5), (3, 7), (4, 4), (4, 12), (5, 1), (6, 2), (7, 5), (8, 10),
    (9, 6), (10, 9), (11, 2), (11, 3), (12, 9), (13, 1), (14, 1), (15, 7), (16, 1), (17, 5),
    (18, 12), (19, 7), (20, 3);

-- ============================================================
-- 러닝 기록
--   1) 후기를 쓴 회원은 후기 2시간 전에 완주한 기록
--   2) GPS 로 만든 코스는 만든 사람이 완주한 기록
--   3) 일부 회원은 중간에 그만둔 기록 (코스 거리의 60%)
--   페이스는 회원별로 300~419초/km 사이에서 고정
-- ============================================================
INSERT INTO running_record (member_id, course_id, started_at, ended_at, elapsed_seconds, distance_meters,
                            average_pace_seconds, completion_status, created_at, updated_at)
SELECT r.member_id, r.course_id,
       r.started_at,
       r.started_at + make_interval(secs => r.elapsed),
       r.elapsed, r.distance, r.pace, r.status,
       r.started_at + make_interval(secs => r.elapsed),
       r.started_at + make_interval(secs => r.elapsed)
  FROM (
    SELECT rv.member_id, rv.course_id,
           rv.created_at - interval '2 hours' AS started_at,
           c.distance_meters AS distance,
           300 + (rv.member_id * 37) % 120 AS pace,
           c.distance_meters * (300 + (rv.member_id * 37) % 120) / 1000 AS elapsed,
           'COMPLETED' AS status
      FROM review rv
      JOIN course c ON c.course_id = rv.course_id
    UNION ALL
    SELECT c.member_id, c.course_id,
           c.created_at - interval '1 hour',
           c.distance_meters,
           300 + (c.member_id * 37) % 120,
           c.distance_meters * (300 + (c.member_id * 37) % 120) / 1000,
           'COMPLETED'
      FROM course c
     WHERE c.source_type = 'GPS'
    UNION ALL
    SELECT m.member_id, c.course_id,
           c.created_at + make_interval(days => m.member_id::int, hours => 7),
           c.distance_meters * 6 / 10,
           300 + (m.member_id * 37) % 120,
           c.distance_meters * 6 / 10 * (300 + (m.member_id * 37) % 120) / 1000,
           'INCOMPLETE'
      FROM course c
      JOIN member m ON m.member_id <> c.member_id
     WHERE (c.course_id * 5 + m.member_id) % 11 = 0
       AND c.created_at + make_interval(days => m.member_id::int, hours => 8) < now()
  ) r;

-- ============================================================
-- 러너 모집 (크루) : 1~4 는 예정, 5~6 은 지난 모임
-- ============================================================
-- 출발지·도착지(NOT NULL)는 코스의 출발지·도착지를 그대로 쓴다
INSERT INTO crew (crew_id, course_id, name, start_at, mannerscore_limit, goal_pace_seconds, max_participants,
                  start_point, end_point, created_at, updated_at)
SELECT v.id, v.course_id, v.name,
       ((current_date + v.day_offset) + v.start_time) AT TIME ZONE 'Asia/Seoul',
       v.score_limit, v.pace, v.max_participants,
       co.start_point, co.end_point,
       now() - make_interval(days => v.created_days_ago),
       now() - make_interval(days => v.created_days_ago)
  FROM (VALUES
    (1, 1, '여의도 야간 러닝 같이 해요',  2,  time '20:00', 40,   360, 6, 3),
    (2, 3, '석촌호수 새벽 5km',          1,  time '06:00', NULL, 330, 4, 2),
    (3, 5, '서울숲 초보 환영 크루',       5,  time '09:00', 30,   420, 8, 1),
    (4, 9, '양재천 10K 페이스메이커',     7,  time '07:30', 50,   300, 5, 1),
    (5, 2, '망원 한강 선셋런',           -3,  time '18:30', NULL, 360, 6, 8),
    (6, 7, '남산 업힐 훈련',            -10, time '07:00', 45,   390, 5, 15)
  ) v(id, course_id, name, day_offset, start_time, score_limit, pace, max_participants, created_days_ago)
  JOIN course co ON co.course_id = v.course_id;

INSERT INTO crew_participant (crew_id, member_id, is_host, random_nickname, joined_at, canceled_at)
SELECT v.crew_id, v.member_id, v.is_host, v.nickname,
       c.created_at + make_interval(hours => v.joined_after_hours),
       CASE WHEN v.canceled THEN c.created_at + make_interval(hours => v.joined_after_hours + 5) END
  FROM (VALUES
    (1, 4,  true,  '날쌘 치타',     0,  false),
    (1, 1,  false, '느긋한 거북이', 3,  false),
    (1, 7,  false, '용감한 사자',   10, false),
    (1, 8,  false, '졸린 판다',     20, false),
    (2, 3,  true,  '부지런한 다람쥐', 0, false),
    (2, 5,  false, '씩씩한 펭귄',   6,  false),
    (2, 9,  false, '조용한 고양이', 12, false),
    (3, 2,  true,  '명랑한 강아지', 0,  false),
    (3, 10, false, '수줍은 토끼',   2,  false),
    (3, 6,  false, '튼튼한 코끼리', 4,  false),
    (3, 8,  false, '배고픈 곰',     5,  true),
    (4, 6,  true,  '빠른 독수리',   0,  false),
    (4, 7,  false, '침착한 부엉이', 8,  false),
    (5, 1,  true,  '노을 보는 여우', 0, false),
    (5, 2,  false, '신난 수달',     4,  false),
    (5, 4,  false, '바쁜 꿀벌',     9,  false),
    (5, 9,  false, '느긋한 나무늘보', 30, false),
    (6, 5,  true,  '산타는 산양',   0,  false),
    (6, 1,  false, '숨찬 하마',     5,  false),
    (6, 6,  false, '끈기있는 개미', 24, false),
    (6, 10, false, '웃는 돌고래',   48, false)
  ) v(crew_id, member_id, is_host, nickname, joined_after_hours, canceled)
  JOIN crew c ON c.crew_id = v.crew_id;

INSERT INTO crew_comment (crew_id, member_id, content, created_at, updated_at)
SELECT v.crew_id, v.member_id, v.content,
       c.created_at + make_interval(hours => v.after_hours),
       c.created_at + make_interval(hours => v.after_hours)
  FROM (VALUES
    (1, 4,  '여의나루역 2번 출구에서 모여요!', 1),
    (1, 1,  '처음인데 페이스 따라갈 수 있을까요?', 4),
    (1, 4,  '천천히 맞춰서 뛸게요. 걱정 마세요 :)', 5),
    (2, 5,  '비 오면 취소인가요?', 7),
    (2, 3,  '약한 비는 진행하고 많이 오면 취소할게요.', 8),
    (3, 10, '러닝화 없이 운동화로 가도 되나요?', 3),
    (3, 2,  '네 편한 운동화면 충분해요!', 3),
    (4, 7,  '10K 처음 도전합니다. 잘 부탁드려요.', 9),
    (5, 2,  '노을 진짜 예뻤어요. 다음에 또 해요!', 200),
    (6, 6,  '업힐 너무 힘들었지만 뿌듯하네요.', 260)
  ) v(crew_id, member_id, content, after_hours)
  JOIN crew c ON c.crew_id = v.crew_id;

-- ============================================================
-- 매너점수 : 지난 크루(5, 6) 참가자끼리 평가, 점수는 50 + 좋아요 - 싫어요 (임시 규칙)
-- ============================================================

-- applies_at(점수 반영 시각, V4)은 평가 1일 뒤로 넣어 이미 반영된 평가로 둔다
INSERT INTO mannerscore_vote (voter_id, target_id, is_like, created_at, updated_at, applies_at)
SELECT v.voter_id, v.target_id, v.is_like,
       c.start_at + interval '3 hours', c.start_at + interval '3 hours',
       c.start_at + interval '1 day 3 hours'


  FROM (VALUES
    (5, 1, 2, true),  (5, 1, 4, true),  (5, 2, 1, true),  (5, 2, 9, false),
    (5, 4, 1, true),  (5, 4, 9, true),  (5, 9, 2, true),
    (6, 5, 1, true),  (6, 5, 6, true),  (6, 6, 5, true),  (6, 6, 10, false),
    (6, 10, 5, true), (6, 1, 5, true),  (6, 1, 10, true), (6, 10, 1, true)
  ) v(crew_id, voter_id, target_id, is_like)
  JOIN crew c ON c.crew_id = v.crew_id;

INSERT INTO mannerscore (member_id, score, like_count, dislike_count, created_at, updated_at)
SELECT m.member_id,
       50 + count(v.*) FILTER (WHERE v.is_like) - count(v.*) FILTER (WHERE NOT v.is_like),
       count(v.*) FILTER (WHERE v.is_like),
       count(v.*) FILTER (WHERE NOT v.is_like),
       m.created_at, now()
  FROM member m
  LEFT JOIN mannerscore_vote v ON v.target_id = m.member_id
 GROUP BY m.member_id, m.created_at;

-- ============================================================
-- 약관 : 이용약관은 v1.0 → v1.1 개정, 개인정보 처리방침은 동의 대상 아님
-- ============================================================
INSERT INTO terms (terms_id, type, title, created_at, updated_at) VALUES
    (1, 'SERVICE',            '서비스 이용약관',          now() - interval '120 days', now() - interval '10 days'),
    (2, 'PRIVACY_COLLECTION', '개인정보 수집 및 이용 동의', now() - interval '120 days', now() - interval '120 days'),
    (3, 'LOCATION',           '위치기반 서비스 이용 동의',  now() - interval '120 days', now() - interval '120 days'),
    (4, 'PRIVACY_POLICY',     '개인정보 처리방침',         now() - interval '120 days', now() - interval '120 days');

INSERT INTO terms_revision (terms_revision_id, terms_id, version, content, is_mandatory, created_at, updated_at) VALUES
    (1, 1, '1.0', '제1조(목적) 이 약관은 RunP 서비스 이용에 관한 조건과 절차를 정합니다. (더미)', true,  now() - interval '120 days', now() - interval '120 days'),
    (2, 1, '1.1', '제1조(목적) 이 약관은 RunP 서비스 이용에 관한 조건과 절차를 정합니다. 제5조(크루) 조항을 추가했습니다. (더미)', true, now() - interval '10 days', now() - interval '10 days'),
    (3, 2, '1.0', '수집 항목: 아이디, 이메일, 휴대폰 번호. 보유 기간: 회원 탈퇴 시까지. (더미)', true,  now() - interval '120 days', now() - interval '120 days'),
    (4, 3, '1.0', '러닝 경로 기록과 주변 코스 추천을 위해 위치 정보를 이용합니다. (더미)', true,  now() - interval '120 days', now() - interval '120 days'),
    (5, 4, '1.0', 'RunP 는 개인정보 보호법에 따라 이용자의 개인정보를 처리합니다. (더미)', false, now() - interval '120 days', now() - interval '120 days');

-- 모든 회원은 가입 시점의 필수 약관에 동의. 이용약관 v1.1 이전 가입자(전원)는 v1.0 에도 동의한 이력이 있다.
INSERT INTO member_terms (member_id, terms_revision_id, agreed_at, created_at, updated_at)
SELECT m.member_id, tr.terms_revision_id,
       greatest(m.created_at, tr.created_at),
       greatest(m.created_at, tr.created_at),
       greatest(m.created_at, tr.created_at)
  FROM member m
  JOIN terms_revision tr ON tr.is_mandatory
 WHERE tr.terms_revision_id <> 1 OR m.created_at < (SELECT created_at FROM terms_revision WHERE terms_revision_id = 2);

-- ============================================================
-- 고객센터 / 안내
-- ============================================================
INSERT INTO inquiry (member_id, type, status, title, content, answer, answered_at, created_at, updated_at) VALUES
    (7,  '계정', 'PENDING',  '비밀번호를 잊어버렸어요', '로그인이 안 되는데 비밀번호 재설정은 어디서 하나요?', NULL, NULL, now() - interval '1 day', now() - interval '1 day'),
    (2,  '코스', 'ANSWERED', '코스 경로 수정이 가능한가요?', '등록한 코스의 경로를 조금 바꾸고 싶어요.', '현재는 경로 수정이 지원되지 않아 삭제 후 다시 등록해 주세요.', now() - interval '18 days', now() - interval '20 days', now() - interval '18 days'),
    (9,  '버그', 'ANSWERED', '러닝 기록이 중간에 끊겨요', '화면이 꺼지면 기록이 멈추는 것 같아요.', '화면 켜짐 유지 기능을 추가했습니다. 최신 버전으로 업데이트해 주세요.', now() - interval '12 days', now() - interval '15 days', now() - interval '12 days'),
    (4,  '크루', 'PENDING',  '크루 인원 변경 문의', '모집 인원을 모집 중에 늘릴 수 있나요?', NULL, NULL, now() - interval '2 days', now() - interval '2 days'),
    (10, '기타', 'PENDING',  '제휴 문의', '러닝 크루 운영 중인데 제휴가 가능할까요?', NULL, NULL, now() - interval '6 hours', now() - interval '6 hours');

INSERT INTO notice (title, content, created_at, updated_at) VALUES
    ('RunP 서비스 오픈 안내', '서울 러닝 코스 공유 서비스 RunP 가 오픈했습니다. 많은 이용 부탁드립니다.', now() - interval '100 days', now() - interval '100 days'),
    ('서비스 이용약관 개정 안내', '크루 관련 조항이 추가되어 이용약관이 v1.1 로 개정되었습니다.', now() - interval '10 days', now() - interval '10 days'),
    ('정기 점검 안내', '매주 화요일 새벽 4시~5시 정기 점검이 진행됩니다.', now() - interval '3 days', now() - interval '3 days');

INSERT INTO faq (question, answer, seq, created_at, updated_at) VALUES
    ('코스는 어떻게 등록하나요?', 'GPS 로 직접 달리며 기록하거나 지도에서 경로를 그려 등록할 수 있습니다.', 1, now() - interval '100 days', now() - interval '100 days'),
    ('완주 인정 기준이 뭔가요?', '코스 경로를 따라 끝까지 달리면 완주로 인정됩니다.', 2, now() - interval '100 days', now() - interval '100 days'),
    ('매너점수는 어떻게 오르나요?', '크루 러닝 후 함께 달린 러너에게 좋은 평가를 받으면 올라갑니다.', 3, now() - interval '100 days', now() - interval '100 days'),
    ('크루 참여를 취소할 수 있나요?', '모임 시작 전까지 크루 상세 화면에서 취소할 수 있습니다.', 4, now() - interval '100 days', now() - interval '100 days'),
    ('회원 탈퇴는 어디서 하나요?', '마이페이지 > 설정 > 회원 탈퇴에서 진행할 수 있습니다.', 5, now() - interval '100 days', now() - interval '100 days');

INSERT INTO guide (type, title, content, seq, created_at, updated_at) VALUES
    ('HOW_TO_USE', '코스 찾기',        '지도에서 자치구를 선택하면 주변 코스를 볼 수 있습니다.', 1, now() - interval '100 days', now() - interval '100 days'),
    ('HOW_TO_USE', '러닝 시작하기',    '코스 상세에서 시작 버튼을 누르면 기록이 시작됩니다.', 2, now() - interval '100 days', now() - interval '100 days'),
    ('RULE',       '크루 매너',        '약속 시간을 지키고 함께 달리는 러너를 배려해 주세요.', 1, now() - interval '100 days', now() - interval '100 days'),
    ('RULE',       '후기 작성 규칙',    '욕설·광고성 후기는 사전 안내 없이 삭제될 수 있습니다.', 2, now() - interval '100 days', now() - interval '100 days'),
    ('CAUTION',    '야간 러닝 주의',    '밝은 옷을 입고 조명이 있는 길을 이용해 주세요.', 1, now() - interval '100 days', now() - interval '100 days'),
    ('CAUTION',    '자전거 도로 주의',  '한강·하천 코스는 자전거 도로와 겹치니 보행로를 이용해 주세요.', 2, now() - interval '100 days', now() - interval '100 days');

-- ============================================================
-- 모임 댓글·러닝 테스트용 (hyunwookkkang)
--   * id 는 101 번대를 써서 위의 데이터와 겹치지 않게 한다 (시퀀스는 맨 아래 setval 이 맞춘다)
--   * 회원 A(dummy_a, 101) / C(dummy_c, 103) 는 모든 테스트 모임 참가자, B(dummy_b, 102) 는 비참가자
--   * 모임 101: 댓글 테스트용 (약속 = 실행 시각 + 1일)
--   * 모임 102 ~ 104: 러닝 시작·종료 테스트용. 약속 시간은 실행 시각 기준이라 테스트 전에 이 파일을 다시 실행한다
--       102 시작 가능 (now() + 3분) / 103 이른 모임 (now() + 1시간) / 104 마감 지난 모임 (now() - 5시간)
--   * 모임 좌표 컬럼이 아직 없어서 러닝 API 요청에 출발지·도착지를 담아 보낸다
--       코스 102 기준 출발지 37.510, 127.100 / 도착지 37.520, 127.100
-- ============================================================
INSERT INTO member (member_id, login_id, password, email, phone, created_at, updated_at)
SELECT v.id, v.login_id, -- 평문 'password1234!' 의 BCrypt 해시 (로그인 시 이 비밀번호를 쓴다)
       '$2a$10$Cbp5dsBYVghdzbaXUweyAOPE7vbBlqrMqF1QdWnc75xhno.rCSYK.', v.login_id || '@example.com', v.phone, now(), now()
  FROM (VALUES
    (101, 'dummy_a', '010-9000-0001'),
    (102, 'dummy_b', '010-9000-0002'),
    (103, 'dummy_c', '010-9000-0003')
  ) v(id, login_id, phone);

INSERT INTO course (course_id, member_id, location_id, location_id2, name, description, photo_url, thumbnail_url,
                    source_type, course_type, distance_meters, path, start_point, end_point, created_at, updated_at)
SELECT v.id, 101, d.location_id, NULL, v.name, v.description, NULL,
       'https://picsum.photos/seed/runp-course-' || v.id || '/600/400',
       'DRAW', v.course_type,
       round(ST_Length(g.path::geography))::int,
       g.path, ST_StartPoint(g.path), ST_EndPoint(g.path),
       now(), now()
  FROM (VALUES
    (101, '더미 석촌호수 코스',   '모임 댓글 테스트용 코스.', 'LOOP',
          'LINESTRING(127.100 37.510, 127.105 37.512, 127.100 37.510)'),
    (102, '더미 러닝 직선 코스', '러닝 시작·종료 테스트용 남북 직선 코스 (약 1.1km).', 'ONE_WAY',
          'LINESTRING(127.100 37.510, 127.100 37.520)')
  ) v(id, name, description, course_type, wkt)
 CROSS JOIN LATERAL (SELECT ST_GeomFromText(v.wkt, 4326) AS path) g
  JOIN seed_district d ON d.gu = '송파구';

INSERT INTO crew (crew_id, course_id, name, start_at, mannerscore_limit, goal_pace_seconds, max_participants,
                  start_point, end_point, created_at, updated_at)
SELECT v.id, v.course_id, v.name, now() + v.start_after, NULL, NULL, v.max_participants,
       co.start_point, co.end_point, now(), now()
  FROM (VALUES
    (101, 101, '더미 새벽 러닝 모임',       interval '1 day',     10),
    (102, 102, '더미 러닝 시작 가능 모임',  interval '3 minutes', 4),
    (103, 102, '더미 러닝 이른 모임',       interval '1 hour',    4),
    (104, 102, '더미 러닝 마감 지난 모임',  interval '-5 hours',  4)
  ) v(id, course_id, name, start_after, max_participants)
  JOIN course co ON co.course_id = v.course_id;

INSERT INTO crew_participant (crew_id, member_id, is_host, random_nickname, joined_at, canceled_at)
SELECT c.crew_id, v.member_id, v.is_host, v.nickname, now(), NULL
  FROM crew c
 CROSS JOIN (VALUES
    (101, true,  '달리는 치타'),
    (103, false, '날쌘 토끼')
  ) v(member_id, is_host, nickname)
 WHERE c.crew_id BETWEEN 101 AND 104;

-- A·C 가 하나씩 써 둔 댓글 (본인 댓글 수정·삭제, 남의 댓글 수정 403 확인용)
INSERT INTO crew_comment (crew_id, member_id, content, created_at, updated_at) VALUES
    (101, 101, '6시 55분에 석촌호수 입구에서 모여요.', now(), now()),
    (101, 103, '저는 5분 정도 늦을 수도 있어요!',      now(), now());

-- ============================================================
-- 집계 컬럼을 실제 데이터와 맞춘다
-- ============================================================
UPDATE course c
   SET like_count       = (SELECT count(*) FROM course_like l WHERE l.course_id = c.course_id AND l.deleted_at IS NULL),
       review_count     = (SELECT count(*) FROM review r WHERE r.course_id = c.course_id AND r.deleted_at IS NULL),
       completion_count = (SELECT count(*) FROM running_record rr
                            WHERE rr.course_id = c.course_id AND rr.deleted_at IS NULL AND rr.completion_status = 'COMPLETED');

-- ============================================================
-- id 를 직접 넣은 테이블은 identity 시퀀스를 최댓값 뒤로 옮겨, 앱에서 INSERT 할 때 충돌하지 않게 한다
-- ============================================================
SELECT setval(pg_get_serial_sequence('member', 'member_id'), (SELECT max(member_id) FROM member));
SELECT setval(pg_get_serial_sequence('tag', 'tag_id'), (SELECT max(tag_id) FROM tag));
SELECT setval(pg_get_serial_sequence('course', 'course_id'), (SELECT max(course_id) FROM course));
SELECT setval(pg_get_serial_sequence('review', 'review_id'), (SELECT max(review_id) FROM review));
SELECT setval(pg_get_serial_sequence('crew', 'crew_id'), (SELECT max(crew_id) FROM crew));
SELECT setval(pg_get_serial_sequence('terms', 'terms_id'), (SELECT max(terms_id) FROM terms));
SELECT setval(pg_get_serial_sequence('terms_revision', 'terms_revision_id'), (SELECT max(terms_revision_id) FROM terms_revision));

COMMIT;
