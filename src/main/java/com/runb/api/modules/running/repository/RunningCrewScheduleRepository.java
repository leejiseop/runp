package com.runb.api.modules.running.repository;

import com.runb.api.modules.crew.entity.Crew;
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
}
