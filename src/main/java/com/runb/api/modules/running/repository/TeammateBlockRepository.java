package com.runb.api.modules.running.repository;

import com.runb.api.modules.member.entity.MemberBlock;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * 같이 뛴 동료 차단·해제에서 쓰는 차단 조회·저장 (러닝 결과 화면용)
 * 차단 목록·목록에서 해제는 member 모듈(MemberBlockRepository)이 맡고, 여기는 필요한 것만 따로 둔다
 * "차단 중" = 해제하지 않은(deleted_at 없음) 행. DB 유일 제약(uk_member_block_pair)도 해제하지 않은 행만 본다
 */
@org.springframework.stereotype.Repository
public interface TeammateBlockRepository extends Repository<MemberBlock, Long> {

    // 저장하면서 바로 INSERT 해서, 유일 제약 위반을 이 자리에서 알 수 있게 한다
    MemberBlock saveAndFlush(MemberBlock block);

    // 내가 이 회원을 차단 중인 행 (해제한 행은 빼고)
    Optional<MemberBlock> findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(Long blockerId, Long blockedId);

    // 주어진 회원들 중 내가 차단 중인 회원 ID (팀원 목록 isBlocked 를 한 번에 계산)
    @Query("""
            SELECT b.blocked.id FROM MemberBlock b
            WHERE b.blocker.id = :blockerId AND b.blocked.id IN :blockedIds AND b.deletedAt IS NULL
            """)
    List<Long> findBlockedIds(@Param("blockerId") Long blockerId, @Param("blockedIds") Collection<Long> blockedIds);
}
