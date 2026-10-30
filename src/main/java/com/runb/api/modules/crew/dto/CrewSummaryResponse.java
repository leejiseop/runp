package com.runb.api.modules.crew.dto;

import com.runb.api.modules.crew.repository.CrewSummary;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 모임 목록 조회(GET /api/crews/crewsList) 응답의 모임 한 개 (모임 카드 한 장)
 * 노션 API 명세의 crews[] 안 항목과 1:1로 맞춤
 *
 * @param crewDate              모임 출발 일시 (서울 시간, 예: 2026-10-25T07:30:00)
 * @param mannerLimit           매너점수 제한 (null 이면 제한 없음)
 * @param goalPace              목표 페이스 (km 당 "mm:ss", null 이면 자율)
 * @param courseThumbnailUrl    코스 썸네일 URL (없으면 null)
 * @param hasBlockedParticipant 로그인한 회원이 차단한 사람이 이 모임에 있는지 (누구인지는 알려주지 않는다)
 * @param distanceMeters        내 위치에서 모임 출발지까지 거리(m, 반올림). sort=DISTANCE 일 때만 있고 나머지는 null
 */
public record CrewSummaryResponse(
        Long crewId,
        Long courseId,
        String crewName,
        String courseName,
        String courseThumbnailUrl,
        String locationName,
        LocalDateTime crewDate,
        Integer mannerLimit,
        Integer maxParticipants,
        Integer currentParticipants,
        String goalPace,
        Boolean hasBlockedParticipant,
        RecruitmentStatus recruitmentStatus,
        Integer distanceMeters
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    public static CrewSummaryResponse from(CrewSummary crew) {
        int current = Math.toIntExact(crew.currentParticipants());
        return new CrewSummaryResponse(
                crew.crewId(),
                crew.courseId(),
                crew.crewName(),
                crew.courseName(),
                crew.courseThumbnailUrl(),
                crew.locationName(),
                crew.startAt().atZoneSameInstant(SEOUL).toLocalDateTime(),
                crew.mannerLimit(),
                crew.maxParticipants(),
                current,
                toPace(crew.goalPaceSeconds()),
                Boolean.TRUE.equals(crew.hasBlockedParticipant()),
                RecruitmentStatus.of(current, crew.maxParticipants()),
                crew.distanceMeters() == null ? null : (int) Math.round(crew.distanceMeters())
        );
    }

    // 330(초) -> "05:30" (대기화면 응답에서도 쓴다)
    static String toPace(Integer seconds) {
        if (seconds == null) {
            return null;
        }
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }
}
