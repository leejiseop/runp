package com.runb.api.modules.crew.repository;

import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CrewParticipantRepository extends JpaRepository<CrewParticipant, CrewParticipantId> {

    // 참가 취소하지 않은 참가자인지 확인
    boolean existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(Long crewId, Long memberId);

    // 댓글 작성자들의 모임 닉네임을 한 번에 조회 (참가 취소한 사람 포함)
    List<CrewParticipant> findById_CrewIdAndId_MemberIdIn(Long crewId, Collection<Long> memberIds);
}
