package com.runb.api.modules.course.repository;

import com.runb.api.modules.course.dto.CourseSummaryResponse;
import com.runb.api.modules.course.entity.Course;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 코스 Repository (주석이 너무 길면 아래로 옮기겠습니다)
 * 아래 native query들은 PostGIS(PostgreSQL 지도 계산 확장) 함수를 사용
 *
 * [자주 쓰는 PostGIS 함수]
 * ST_GeomFromText(글자, 4326)
 *  - 글자로 적힌 경로를 지도 위의 선으로 바꿈
 *  - 4326: "GPS 위도/경도 좌표"라는 표시
 *  - 예: ST_GeomFromText('LINESTRING(126.98 37.51, 126.99 37.51)', 4326) -> 두 점을 잇는 선
 *
 * ST_Length(선)
 *  - 선의 길이를 잼
 *  - 예: ST_Length(CAST(경로 AS geography)) -> 1000.5(m)
 *
 * ST_Intersection(A, B)
 *  - A 중에서 B와 겹치는 부분만 남김
 *  - 예: ST_Intersection(코스 조각, 띠) -> 코스 조각 중 띠 안에 들어간 부분만
 *
 * ST_DumpSegments(선)
 *  - 선을 짧은 조각들로 자름 (FROM 뒤에 써서 조각 하나하나를 s.geom으로 꺼냄)
 *  - 예: FROM ST_DumpSegments(코스 경로) -> A-B-C 코스를 [A-B], [B-C] 조각으로
 *
 * ST_DWithin(A, B, 거리)
 *  - A와 B가 그 거리 안에 있는지 확인 (맞으면 true)
 *  - 예: ST_DWithin(CAST(코스 경로 AS geography), CAST(내 출발점 AS geography), 100) -> 내 출발점이 코스에서 100m 안이면 true
 *
 * ST_StartPoint(선)
 *  - 선의 첫번째 점을 꺼냄
 *  - 예: ST_StartPoint(내 경로) -> 내가 출발한 위치
 *
 * ====== CAST 사용법 =====
 *  - 값의 종류를 바꿈
 *  - CAST(경로 AS geography): "m 단위"로 길이를 재거나 넓히고 싶을 때
 *  - CAST(띠 AS geometry): 코스 경로(geometry)와 비교하려고 종류를 다시 맞출 때
 */

@Repository
public interface CourseRepository extends JpaRepository<Course, Long> {

    /**
     * 경로의 실제 길이(m)를 DB(PostGIS)에게 계산시킨다.
     * - ST_GeomFromText(.., 4326): 글자를 지도 도형으로 바꿈 (4326 = GPS 좌표 꼬리표)
     * - CAST(.. AS geography): 지구가 둥근 걸 반영해서 "미터" 단위로 재라는 뜻
     *   (이게 없으면 위도·경도 숫자 차이로 재서 엉뚱한 값이 나온다)
     * - ST_Length: 선의 길이
     * @param pathWkt 경로를 글자로 적은 것. 예: "LINESTRING (126.9958 37.5101, 126.9975 37.5125)"
     *                SQL 안의 :pathWkt 자리에 들어간다
     * Wkt: Well-Known Text
     * @return 경로 길이(m)
     */
    @Query(value = """
            SELECT ST_Length(CAST(ST_GeomFromText(:pathWkt, 4326) AS geography))
            """, nativeQuery = true)
    Double calculateLengthMeters(@Param("pathWkt") String pathWkt);

    /**
     * [완주 판정용] 코스 중 내가 뛴 비율 (0.0 ~ 1.0)
     * 내가 뛴 길이 이 코스를 몇 % 지나갔나?
     *
     * 계산 순서:
     * 1. ST_GeomFromText(:runPathWkt, 4326) : 내가 뛴 경로(글자) -> 지도 도형
     *      :runPathWkt : 프론트에서 받은 경로를 글자로 바꾼 것
     *      을 DB가 계산할 수 있는 선으로 바꿈
     * 2. ST_Buffer(CAST(.. AS geography), : bufferM)
     *          : 내 경로를 양 옆으로 bufferM 미터씩 넓힌 띠(GPS 오차 감안), geography로 바꿔야 미터 단위로 넓힐 수 있음
     *          CAST(... AS geography): 미터 단위로 넓히려는 변환
     * 3. ST_DumpSegments(c.path) : 코스 경로를 짧은 구간들로 자름 -> 왕복/두 바퀴 처럼 같은 길을 여러번 지나는 코스도 빠짐없이 세기 위해
     *                              (통째로 계산하면 겹치는 길을 한 번만 세서 비율이 절반으로 나옴)
     * 4. 구간마다 ST_Intersection(구간, 띠) : 띠 안에 들어온 부분의 길이를 재고
     * 5. SUM(...) : 전부 더한 뒤
     * 6. ÷ 코스 전체 길이 : 비율
     *
     * 코스가 없으면 null을 돌려줌
     */
    @Query(value = """
        SELECT (
                SELECT SUM(ST_Length(CAST(ST_Intersection(
                                          s.geom,
                                          CAST(ST_Buffer(CAST(ST_GeomFromText(:runPathWkt, 4326) AS geography), :bufferM) AS geometry)
                )AS geography)))
                FROM ST_DumpSegments(c.path) s        
        ) / ST_Length(CAST(c.path AS geography))
        FROM course c
        WHERE c.course_id = :courseId
""", nativeQuery = true)
    Double calculateCourseCoverage(
            @Param("courseId") Long courseId,
            @Param("runPathWkt") String runPathWkt,
            @Param("bufferM") double bufferM
    );

    /**
     * [유사 코스 판정용] 내 경로와 비슷한 기존 코스 후보를 찾음
     *
     * [부르는 곳] CourseMatchService.findSimilarCourse
     *      <- GpsCourseService.findSimilarCourse
     *      <- POST /api/gps/courses/similar (러닝 기록 화면이 열릴 때)
     * [돌려주는 것] 후보마다 courseId, 커버율 2개, 코스 길이 -> Service가 80% / 거리 80~120%로 최종 판단
     *
     * 계산 순서:
     * 1. run: 내 경로를 도형으로 바꾸고, 띠(양옆 bufferM)를 한 번만 만들어 둠
     *    run_piece: 내 띠를 작은 조각(점 64개 이하)으로 잘라 둠
     * 2. candidate: 내 출발점이 코스 경로 startRadiusM 안을 지나는 코스만 추리고(ST_DWithin), 후보마다 코스 띠를 한 번만 만들어 둠
     *      -> 루프는 아무 지점에서나 출발할 수 있어, 코스의 출발점이 아닌 코스 경로 위 어디든으로 비교
     *      -> 모든 코스와 겹침을 계산하면 느리기 때문에 먼저 추리는 것
     *    candidate_piece: 후보 코스 띠도 작은 조각으로 잘라 둠
     * 3. scored: 후보마다 숫자 3개를 한 번만 계산 (구간별 합산 방식은 calculateCourseCoverage와 같음)
     *  - courseCoverage: 코스 중 내가 뛴 비율
     *  - runCoverage: 내가 뛴 길 중 코스 위였던 비율 (코스 밖으로 많이 벗어나지 않았나)
     *  - courseLengthM: 코스 길이 (내 거리와 비교용)
     * 4. 두 비율 중 작은 값이 큰 순서로 최대 limit개 (가장 비슷한 코스가 맨 앞)
     * 몇 % 이상을 같은 코스로 볼지는 Service에서 판단
     *
     * 속도 개선 (이슈번호 #140), 833개 좌표 코스 3개와 비교 기준:
     *  1차) 22초 -> 약 2.3초: 반복 계산 제거
     *  - 예전에는 경로 조각(ST_DumpSegments)마다 상대 경로의 띠를 다시 만들어서, 긴 코스(예: 833개 좌표)와 비교하면 22초 소요
     *  - AS MATERIALIZED: 이 WITH 결과는 한 번만 계산해서 저장해두고, 다시 쓸 때는 저장한 걸 꺼내 쓰라고 지정하는 말
     *      (없으면 PostgreSQL이 WITH를 본문에 다시 풀어 넣어서 띠를 또 조각마다 만들게 됨)
     *  - scored도 MATERIALIZED로 묶은 이유: 커버율을 SELECT와 ORDER BY에서 두 번 쓰는데, 안 묶으면 두 번 계산함
     *  2차) 약 2.3초 -> 0.4초: 띠 조각내기
     *  - 띠는 점이 2천 개 넘는 큰 다각형이라, 경로 조각 하나를 겹쳐 볼 때마다 오래 걸림
     *  - ST_Subdivide(띠, 64): 띠를 점 64개 이하의 작은 조각들로 자름 (조각끼리 겹치지 않아서 길이를 더해도 결과가 같음)
     *  - s.geom && p.geom: 경로 조각과 띠 조각을 감싼 네모 상자가 겹칠 때만 실제 계산 (멀리 있는 조각은 바로 건너뜀)
     *
     * 결과 칸 이름을 큰 따옴표로 감싼 이유: PostgreSQL은 따옴표가 없으면 이름을 소문자로 바꿔서
     *  CourseOverlap의 getCourseId() 등과 이름이 맞지 않게 되기 때문
     */
    @Query(value = """
-- 1단계. 내 경로: 도형으로 바꾸고 띠를 한 번만 만듦
WITH run AS MATERIALIZED (
    SELECT g.geom,
           
           CAST(ST_Buffer(CAST(g.geom AS geography), :bufferM) AS geometry) as buffer
    FROM (SELECT ST_GeomFromText(:runPathWkt, 4326) AS geom) g),
    -- 내 띠를 작은 조각(점 64개 이하)으로 잘라 둠 -> 겹침 계산이 빨라짐
    run_piece AS MATERIALIZED (
        SELECT ST_Subdivide(r.buffer, 64) AS geom
        FROM run r
    ),
    -- 2단계. 후보 코스: 삭제되지 않은 코스 중 내 출발점에서 startRadiusM 안을 지나가는 코스만, 코스 띠도 한 번만
    candidate AS MATERIALIZED (
        SELECT 
            c.course_id, 
            c.path,
            CAST(ST_Buffer(CAST(c.path AS geography), 
                 :bufferM) AS geometry) AS buffer
        FROM course c, run r 
        WHERE c.deleted_at IS NULL AND ST_DWithin(CAST(c.path AS geography),
                                       CAST(ST_StartPoint(r.geom) AS geography), :startRadiusM)
    ),
    -- 후보 코스 띠도 작은 조각으로 잘라 둠 (어느 코스의 조각인지 course_id로 구분)
    candidate_piece AS MATERIALIZED (
        SELECT 
            cd.course_id, 
            ST_Subdivide(cd.buffer, 64) AS geom
        FROM candidate cd
    ),
    -- 3단계. 후보마다 숫자 3개를 한 번만 계산
    scored AS MATERIALIZED (
        SELECT cd.course_id AS "courseId",
               -- 숫자 1. 코스 중 내가 뛴 비율 (코스 조각 중 내 띠 조각 안에 들어온 길이 합 / 코스 길이)
               -- COALESCE(..., 0): 겹치는 조각이 하나도 없으면 SUM이 NULL이라 0으로 나올 수 있게 함
               -- (NULL이면 Service 비교에서 500, 정렬에서도 맨 앞에 오게 됨)
        COALESCE((SELECT SUM(ST_Length(CAST(ST_Intersection(s.geom, p.geom) AS geography)))
         FROM ST_DumpSegments(cd.path) s
         JOIN run_piece p ON s.geom && p.geom
             ), 0) / 
        ST_Length(CAST(cd.path AS geography)) AS "courseCoverage",
            -- 숫자 2. 내가 뛴 길 중 코스 위였던 비율 (내 길 조각 중 코스 띠 조각 안에 들어온 길이 합 / 내 길 길이) 
            -- 숫자 1과 같은 이유로 COALESCE
        COALESCE((SELECT SUM(ST_Length(CAST(ST_Intersection(s.geom, p.geom) AS geography)))
         FROM ST_DumpSegments(r.geom) s
         JOIN candidate_piece p ON p.course_id = cd.course_id AND s.geom && p.geom
        ), 0) / 
        ST_Length(CAST(r.geom AS geography)) AS "runCoverage",
            -- 숫자 3. 코스 길이(m), Service에서 내가 뛴 거리와 비교할 때 사용 
        ST_Length(CAST(cd.path AS geography)) AS "courseLengthM"
        FROM candidate cd, run r
    )
    -- 4단계. 두 비율 중 낮은 쪽을 점수로 보고, 점수가 높은 코스부터 (가장 비슷한 코스가 맨 앞)
    SELECT
        t."courseId",
        t."courseCoverage",
        t."runCoverage",
        t."courseLengthM"
    FROM scored t
    ORDER BY LEAST(t."courseCoverage", t."runCoverage") DESC
    LIMIT :limit
""", nativeQuery = true)
    List<CourseOverlap> findSimilarCandidates(
            @Param("runPathWkt") String runPathWkt,
            @Param("bufferM") double bufferM,
            @Param("startRadiusM") double startRadiusM,
            @Param("limit") int limit
    );

    /**
     * 삭제되지 않은 코스가 있는지만 확인 (후기 목록 조회 시 404 판단용)
     * 엔티티를 조회하면 path 같은 geometry 컬럼까지 읽으므로, 존재 여부만 필요할 때는 이걸 쓴다
     */
    boolean existsByIdAndDeletedAtIsNull(Long id);

    /**
     * [코스 상세 조회용] 삭제되지 않은 코스 하나 (없거나 삭제됐으면 빈 Optional -> Service 에서 404)
     * 자치구(location)는 필요할 때 읽는 LAZY 라서 여기서는 같이 읽지 않음 (경계 도형을 안 읽음)
     */
    Optional<Course> findByIdAndDeletedAtIsNull(Long id);

    /**
     * 후기 수 +1 (후기 작성 시)
     * 엔티티 값을 읽어서 +1 하면 동시에 작성될 때 숫자가 덮어써지므로, DB 에서 바로 더한다
     */
    @Modifying
    @Query("UPDATE Course c SET c.reviewCount = c.reviewCount + 1 WHERE c.id = :courseId")
    int increaseReviewCount(@Param("courseId") Long courseId);

    /**
     * 후기 수 -1 (후기 삭제 시). 0 아래로는 내려가지 않는다
     */
    @Modifying
    @Query("UPDATE Course c SET c.reviewCount = c.reviewCount - 1 WHERE c.id = :courseId AND c.reviewCount > 0")
    int decreaseReviewCount(@Param("courseId") Long courseId);


    /**
     * 좋아요 수 +1 (좋아요 등록 시)
     *
     * 자바에서 "읽고 -> +1 -> 저장"하면 동시에 눌렀을 때 하나가 덮어써질 수 있음
     * (예: 둘 다 90 을 읽고 91 을 저장 -> 92 가 아니라 91)
     * -> DB 에서 바로 더해서 동시에 눌러도 정확하게 올라감
     *
     * 이 쿼리는 JPA 를 거치지 않고 DB 를 바로 바꿔서 아래 두 옵션을 씀
     * flushAutomatically: 실행 전에, 아직 DB 에 반영되지 않은 변경(방금 저장한 좋아요, 취소 시간)을 먼저 반영
     *                     -> 안 하면 clear 할 때 그 변경이 반영되지 못하고 사라짐
     * clearAutomatically: 실행 후, JPA 가 들고 있던 엔티티를 비움
     *                     -> 들고 있던 코스는 바뀌기 전 좋아요 수를 갖고 있어서, 다음에 DB 에서 새로 읽게 함
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Course c SET c.likeCount = c.likeCount + 1 WHERE c.id = :courseId")
    int increaseLikeCount(@Param("courseId") Long courseId);

    /**
     * 좋아요 수 -1 (좋아요 취소 시). 0 아래로는 내려가지 않음
     * DB 에서 바로 빼는 이유와 flush·clear 옵션은 increaseLikeCount 와 같음
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Course c SET c.likeCount = c.likeCount - 1 WHERE c.id = :courseId AND c.likeCount > 0")
    int decreaseLikeCount(@Param("courseId") Long courseId);

    /**
     * 코스의 현재 좋아요 수만 꺼냄 (+1/-1 직후 최신 값을 응답에 담을 때 사용)
     */
    @Query("SELECT c.likeCount FROM Course c WHERE c.id = :courseId")
    Integer findLikeCount(@Param("courseId") Long courseId);


    /**
     * [코스 목록 조회용] 검색어·자치구로 코스를 찾아 한 페이지만 가져옴 (GET /api/courses)
     * - deletedAt IS NULL: 삭제된 코스 제외
     * - 코스명 부분 일치: 검색어가 없으면 ''(빈 글자)를 넘겨서 '%%' = 전부 통과
     * - 자치구 코드: 코스의 대표 자치구(location, 코스 등록 때 경로가 가장 길게 지나는 구) 기준
     *   코드가 없으면 ''를 넘겨서 조건을 건너뜀
     * - SELECT new ...CourseSummaryResponse(...): 코스 카드에 필요한 칸만 골라서 가져옴
     *   코스 엔티티를 통째로 가져오면 경로(좌표 최대 2000개)와 자치구 경계까지 읽어서 목록이 느려질 수 있음
     * - 대표 자치구 이름(l.name)도 같은 쿼리에서 가져와서 코스마다 따로 조회하지 않음 (N+1 방지)
     * - liked: 내가 좋아요를 눌렀는지도 같은 쿼리에서 계산 (취소한 좋아요는 제외)
     * 비로그인이면 memberId가 null이라 어떤 좋아요와도 같지 않아서 false
     * - 정렬·페이지는 Pageable로 받음 (CourseSort.toSort())
     * - countQuery: 전체 개수(totalElements)를 셀 때 쓰는 쿼리 (같은 조건)
     *
     * null 대신 ''를 쓰는 이유: PostgreSQL이 null 파라미터의 타입을 몰라서 오류가 날 수 있음
     */
    @Query(value = """
            SELECT new com.runb.api.modules.course.dto.CourseSummaryResponse(
                c.id, c.name, l.name, c.distanceMeters,
                c.likeCount, c.completionCount, c.reviewCount, c.thumbnailUrl, c.createdAt,
                            CASE WHEN EXISTS ( SELECT 1 FROM CourseLike cl 
                                        WHERE cl.course = c AND cl.member.id = 
                                                    :memberId AND cl.deletedAt IS NULL) 
                                                    THEN true ELSE false END)
            FROM Course c
            JOIN c.location l
            WHERE c.deletedAt IS NULL
              AND c.name LIKE CONCAT('%', :keyword, '%')
              AND (:locationCode = '' OR l.code = :locationCode)
            """,
            countQuery = """
            SELECT COUNT(c) FROM Course c
            JOIN c.location l
            WHERE c.deletedAt IS NULL
              AND c.name LIKE CONCAT('%', :keyword, '%')
              AND (:locationCode = '' OR l.code = :locationCode)
            """)
    Page<CourseSummaryResponse> searchCourses(
            @Param("keyword") String keyword,
            @Param("locationCode") String locationCode,
            @Param("memberId") Long memberId,
            Pageable pageable
    );


    /**
     * [내가 만든 코스 조회용] 이 회원이 등록한 코스를 한 페이지만 가져옴 (GET /api/members/me/courses)
     * - 코스 목록(searchCourses)과 같은 카드 모양(CourseSummaryResponse)으로, 필요한 칸만 골라서 가져옴
     * - 삭제된 코스 제외, 대표 자치구 이름도 같은 쿼리에서 가져옴 (N+1 방지)
     * - member_id 에는 인덱스(idx_course_member)가 있음
     */
    @Query(value = """
            SELECT new com.runb.api.modules.course.dto.CourseSummaryResponse(
                c.id, c.name, l.name, c.distanceMeters,
                c.likeCount, c.completionCount, c.reviewCount, c.thumbnailUrl, c.createdAt,
                            CASE WHEN EXISTS (SELECT 1 FROM CourseLike cl WHERE cl.course = c AND cl.member.id =:memberId AND cl.deletedAt IS NULL)
                                        THEN true ELSE false END)
            FROM Course c
            JOIN c.location l
            WHERE c.deletedAt IS NULL
              AND c.member.id = :memberId
            """,
            countQuery = """
            SELECT COUNT(c) FROM Course c
            WHERE c.deletedAt IS NULL
              AND c.member.id = :memberId
            """)
    Page<CourseSummaryResponse> findMyCourses(@Param("memberId") Long memberId, Pageable pageable);

    /**
     * 여러 코스의 ID·이름만 한 번에 가져옴 (예: 내가 쓴 후기 목록에 코스 이름 붙이기)
     * - 후기마다 코스를 따로 조회하면 N+1 이 되므로, 한 페이지의 코스 ID 를 모아 IN 으로 한 번에 조회
     * - 코스 엔티티를 통째로 읽으면 경로(path)까지 읽으므로 두 칸만 고름
     * - 삭제된 코스도 포함 (이미 쓴 후기에는 코스 이름을 그대로 보여준다)
     */
    @Query("SELECT c.id AS id, c.name AS name FROM Course c WHERE c.id IN :ids")
    List<CourseNameView> findNamesByIdIn(@Param("ids") Collection<Long> ids);

    /**
     * 여러 코스의 ID·이름·썸네일만 한 번에 가져옴 (예: 내가 달린 코스 목록에 코스 이름·썸네일 붙이기)
     * - findNamesByIdIn 과 같은 이유로 IN 한 번 + 필요한 칸만 (N+1 방지, 경로 path 를 읽지 않음)
     * - 삭제된 코스도 포함 (이미 달린 기록에는 코스 정보를 그대로 보여준다)
     */
    @Query("SELECT c.id AS id, c.name AS name, c.thumbnailUrl AS thumbnailUrl FROM Course c WHERE c.id IN :ids")
    List<CourseThumbnailView> findThumbnailsByIdIn(@Param("ids") Collection<Long> ids);

    /**
     * 코스 완주 수를 1 올림 (기존 코스 완주 기록 저장 시 사용)
     * 자바에서 "읽고 -> +1 -> 저장"하면 두 사람이 동시에 완주할 때 하나가 덮어써져 빠질 수 있음
     * -> DB에 "지금 값에 1을 더하라"라고 한 번에 시켜서 동시에 와도 정확하게 올라감
     *
     * @Modifying: 조회가 아니라 값을 바꾸는 쿼리라는 표시 (없으면 실행 시 에러)
     * flushAutomatically: 실행 전에 아직 DB에 안 보낸 변경 (방금 저장한 기록 등)을 먼저 보냄
     * clearAutomatically: 실행 후 JPA가 기억하던 엔티티를 비움
     *  -> 비우지 않으면 아래 조회에서 +1 전의 낡은 값을 돌려줄 수 있음
     * PostGIS 함수가 필요 없어서 nativeQuery 없이 JPQL(엔티티 이름 기준 쿼리)로 씀
     * 반환하는 int: 바뀐 줄 수 (코스가 있으면 1, 실제로 코스가 없는 경우는 이전에 걸러짐)
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Course c " +
            "SET c.completionCount = c.completionCount + 1 " +
            "WHERE c.id = :courseId")
    int increaseCompletionCount(@Param("courseId") Long courseId);

    /**
     * 코스의 현재 완주 수만 꺼냄 (+1 직후 최신 값을 응답에 담을 때 사용)
     * 코스 전체를 다시 불러오지 않고 숫자 하나만 읽어서 가벼움
     */
    @Query("SELECT c.completionCount FROM Course c WHERE c.id = :courseId")
    Integer findCompletionCount(@Param("courseId") Long courseId);

    /**
     * 모임 개설 시 코스 행에 쓰기 잠금(SELECT ... FOR UPDATE)을 걸고 조회
     * 같은 코스에 동시에 모임 개설 요청이 와도 한 요청씩 "모임 수 확인 -> 저장"을 하게 해서
     * 동일 코스·동일 출발 시간 모임이 3개를 넘지 않게 한다 (잠금은 트랜잭션이 끝나면 풀림)
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Course c WHERE c.id = :courseId AND c.deletedAt IS NULL")
    Optional<Course> findByIdForUpdate(@Param("courseId") Long courseId);
}

