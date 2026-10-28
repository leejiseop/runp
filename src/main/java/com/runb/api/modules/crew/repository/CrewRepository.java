package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.Crew;
import java.time.OffsetDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewRepository extends JpaRepository<Crew, Long> {

    // 동일 코스·동일 출발 시간에 모집 중인(삭제되지 않은) 모임 수
    long countByCourse_IdAndStartAtAndDeletedAtIsNull(Long courseId, OffsetDateTime startAt);
}
