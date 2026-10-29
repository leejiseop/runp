package com.runb.api.modules.crew.repository;

import java.time.OffsetDateTime;

/**
 * 모임 목록 조회(CrewRepository.searchCrews)에서 DB에서 꺼낸 모임 카드 한 장의 원본 값
 * 응답 모양(서울 시간, "mm:ss" 페이스, 모집 상태)으로 바꾸는 일은 CrewSummaryResponse.from 에서 한다
 *
 * @param currentParticipants   참가 취소하지 않은 참가자 수 (방장 포함)
 * @param hasBlockedParticipant 로그인한 회원이 차단한 사람이 참가 중인지
 */
public record CrewSummary(
        Long crewId,
        Long courseId,
        String crewName,
        String courseName,
        String courseThumbnailUrl,
        String locationName,
        OffsetDateTime startAt,
        Integer mannerLimit,
        Integer maxParticipants,
        Long currentParticipants,
        Integer goalPaceSeconds,
        Boolean hasBlockedParticipant
) {
}
