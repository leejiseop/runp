package com.runb.api.modules.member.dto;

import java.time.OffsetDateTime;

/**
 * 차단 목록의 한 줄 (MemberBlockRepository 의 JPQL 에서 바로 만든다)
 * 차단당한 회원의 아이디·이메일은 내려주지 않는다. 모임에서는 랜덤 닉네임으로만 서로를 알기 때문이다.
 * 모임 밖에서 한 차단이면 nickname·courseId·courseName·ranAt 이 null 이다.
 */
public record MemberBlockResponse(
        Long blockId,               // 차단 ID (차단 해제할 때 쓴다)
        String nickname,            // 함께 뛴 모임에서의 닉네임
        Long courseId,              // 함께 뛴 코스 ID (코스 상세로 이동용)
        String courseName,          // 함께 뛴 코스 이름
        OffsetDateTime ranAt,       // 함께 뛴 모임의 출발 시각
        OffsetDateTime blockedAt    // 차단한 시각
) {
}
