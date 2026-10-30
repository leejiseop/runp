package com.runb.api.modules.crew.repository;

import java.time.OffsetDateTime;

/**
 * 모임 목록 조회(CrewRepository.searchCrews / searchCrewsByDistance)에서 DB에서 꺼낸 모임 카드 한 장의 원본 값
 * 응답 모양(서울 시간, "mm:ss" 페이스, 모집 상태)으로 바꾸는 일은 CrewSummaryResponse.from 에서 한다
 *
 * @param currentParticipants   참가 취소하지 않은 참가자 수 (방장 포함)
 * @param hasBlockedParticipant 로그인한 회원이 차단한 사람이 참가 중인지
 * @param distanceMeters        내 위치에서 모임 출발지까지 거리(m). 거리순 조회일 때만 있고 나머지는 null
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
        Boolean hasBlockedParticipant,
        Double distanceMeters
) {

    // 출발 일시순 조회용 (거리를 계산하지 않음)
    public CrewSummary(Long crewId, Long courseId, String crewName, String courseName, String courseThumbnailUrl,
                       String locationName, OffsetDateTime startAt, Integer mannerLimit, Integer maxParticipants,
                       Long currentParticipants, Integer goalPaceSeconds, Boolean hasBlockedParticipant) {
        this(crewId, courseId, crewName, courseName, courseThumbnailUrl, locationName, startAt, mannerLimit,
                maxParticipants, currentParticipants, goalPaceSeconds, hasBlockedParticipant, null);
    }
}
