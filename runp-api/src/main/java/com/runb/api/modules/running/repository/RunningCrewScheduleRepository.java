package com.runb.api.modules.running.repository;

import com.runb.api.modules.crew.entity.Crew;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 러닝 준비 정보·종료·정리에서 쓰는 모임 일정 조회.
 * 준비 정보는 삭제된 모임을 막아야 해서 deletedAt 을 같이 꺼내 서비스에서 거른다.
 * 모임은 약속 시간 + 4시간 뒤 soft delete 되지만, 그 뒤에 도착한 종료 요청도 마감을 계산해야 하므로
 * 삭제 여부와 상관없이 조회한다. 나중에 Crew 엔티티에 삭제 필터가 붙어도 영향을 받지 않도록 native 쿼리로 둔다.
 * 도착지는 도형(geometry)이라 ST_Y(위도)·ST_X(경도)로 꺼낸다.
 */
@org.springframework.stereotype.Repository
public interface RunningCrewScheduleRepository extends Repository<Crew, Long> {

    @Query(value = """
            SELECT c.course_id AS "courseId", c.start_at AS "startAt",
                   ST_Y(c.start_point) AS "startLatitude", ST_X(c.start_point) AS "startLongitude",
                   ST_Y(c.end_point) AS "endLatitude", ST_X(c.end_point) AS "endLongitude",
                   c.deleted_at AS "deletedAt"
            FROM crew c
            WHERE c.crew_id = :crewId
            """, nativeQuery = true)
    Optional<CrewSchedule> findSchedule(@Param("crewId") Long crewId);

    /**
     * [진행 중 기록 조회] 기록에 모임 ID 가 없어서, 이 기록을 시작한 모임을 찾는다
     * 내가 참가한(취소 안 한) 같은 코스 모임 중 약속 시간이 [startAtFrom, startAtTo] 안인 모임 (가장 늦은 약속 하나)
     * 서비스가 기록 시작 시각으로 범위를 만든다: 약속 5분 전 ~ 마감(약속 + 4시간) 사이에 시작했으면 그 모임의 기록 (종료 검증과 같은 기준)
     * 마감 뒤 삭제된 모임도 찾는다 (진행 중 기록을 정리할 수 있게)
     */
    @Query(value = """
            SELECT c.crew_id AS "crewId", c.start_at AS "startAt"
            FROM crew c
            JOIN crew_participant p ON p.crew_id = c.crew_id
            WHERE p.member_id = :memberId
              AND p.canceled_at IS NULL
              AND c.course_id = :courseId
              AND c.start_at BETWEEN :startAtFrom AND :startAtTo
            ORDER BY c.start_at DESC
            LIMIT 1
            """, nativeQuery = true)
    Optional<RecordCrew> findCrewOfRecord(@Param("memberId") Long memberId,
                                          @Param("courseId") Long courseId,
                                          @Param("startAtFrom") OffsetDateTime startAtFrom,
                                          @Param("startAtTo") OffsetDateTime startAtTo);

    /**
     * [완주 판정 범위] 모임 코스 선을 양옆으로 bufferM 미터씩 넓힌 띠 (WKT, 소수 6자리 ≈ 0.1m)
     * - ST_Buffer(geography): 미터 단위로 넓힌다. quad_segs=2 로 꺾이는 곳·끝의 둥근 부분 꼭짓점을 줄인다 (기본 8)
     * - ST_SimplifyPreserveTopology: toleranceDegrees(도) 보다 작은 굴곡을 펴서 꼭짓점을 줄인다. 구멍(순환 코스 안쪽)은 유지
     * 코스가 삭제됐으면 빈 값
     */
    @Query(value = """
            SELECT ST_AsText(ST_SimplifyPreserveTopology(
                       CAST(ST_Buffer(CAST(co.path AS geography), :bufferM, 'quad_segs=2') AS geometry),
                       :toleranceDegrees), 6)
            FROM crew c
            JOIN course co ON co.course_id = c.course_id
            WHERE c.crew_id = :crewId
              AND co.deleted_at IS NULL
            """, nativeQuery = true)
    Optional<String> findCourseAreaWkt(@Param("crewId") Long crewId,
                                       @Param("bufferM") double bufferM,
                                       @Param("toleranceDegrees") double toleranceDegrees);
}
