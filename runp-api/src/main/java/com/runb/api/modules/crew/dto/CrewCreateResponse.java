package com.runb.api.modules.crew.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 모임 개설 응답
 *
 * @param currentParticipants 현재 참가 인원 (개설 직후에는 방장 1명)
 * @param nicknameList        이 모임의 랜덤 닉네임 목록. 첫 번째 값은 방장 닉네임
 */
public record CrewCreateResponse(
        Long crewId,
        Long courseId,
        String crewName,
        LocalDateTime crewDate,
        Integer mannerLimit,
        Integer maxParticipants,
        Integer currentParticipants,
        String goalPace,
        List<String> nicknameList
) {
}
