package com.runb.api.modules.crew.dto;

/**
 * 모임 참가(POST /api/crews/{crewId}/participants) 응답
 *
 * @param nickname            이 모임에서 받은 랜덤 닉네임 (모임 안에서 중복 없음)
 * @param currentParticipants 참가한 뒤의 현재 인원 (방장 포함)
 */
public record CrewJoinResponse(
        Long crewId,
        String nickname,
        Integer currentParticipants,
        Integer maxParticipants
) {
}
