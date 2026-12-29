package com.runb.api.modules.crew.dto;

import com.runb.api.modules.course.entity.Course;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.repository.CrewWaitingParticipant;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * 모임 대기화면 조회(GET /api/crews/{crewId}/waiting-room) 응답
 * 노션 API 명세와 1:1로 맞춤. 시각은 모두 서울 시간(시간대 표시 없음)
 *
 * @param serverTime 서버 현재 시각. 프론트는 crewDate - serverTime 으로 출발까지 남은 시간을 계산한다
 * @param participants 참여한 순서 (먼저 들어온 사람이 앞). 방장은 위임될 수 있어서 첫 번째가 방장이라는 보장은 없다
 */
public record CrewWaitingRoomResponse(
        LocalDateTime serverTime,
        CrewInfo crew,
        CourseInfo course,
        List<ParticipantInfo> participants
) {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    /**
     * @param confirmDeadline     참가 확정 마감 시각 (출발 confirmMinute 분 전). 지나면 모임 나가기 불가
     * @param confirmMinutes      참가확정시간(분). 방장의 참가확정시간 변경 창에 현재 값으로 보여준다
     * @param currentParticipants 현재 참가 인원 (= participants 개수)
     */
    public record CrewInfo(
            Long crewId,
            String crewName,
            LocalDateTime crewDate,
            LocalDateTime confirmDeadline,
            Integer confirmMinutes,
            Integer mannerLimit,
            Integer maxParticipants,
            Integer currentParticipants,
            String goalPace,
            RecruitmentStatus recruitmentStatus
    ) {
    }

    /**
     * @param distanceMeters 코스 전체 거리 (m)
     * @param thumbnailUrl   코스 썸네일 URL (대기화면 상단 이미지)
     */
    public record CourseInfo(
            Long courseId,
            String courseName,
            Integer distanceMeters,
            String thumbnailUrl
    ) {
    }

    /**
     * 회원 정보 대신 모임 랜덤 닉네임만 내보낸다. 닉네임은 모임 안에서 겹치지 않아 프론트의 목록 key 로 쓴다
     *
     * @param isBlocked   내가 차단한 사용자인지 (본인은 항상 false)
     * @param mannerScore 매너점수 (0~200). 기록이 없으면 기본 100점
     */
    public record ParticipantInfo(
            String nickname,
            boolean isHost,
            boolean isMe,
            boolean isBlocked,
            int mannerScore
    ) {
    }

    public static CrewWaitingRoomResponse of(OffsetDateTime now, Crew crew, List<CrewWaitingParticipant> participants,
                                             Long memberId) {
        Course course = crew.getCourse();
        int current = participants.size();
        CrewInfo crewInfo = new CrewInfo(
                crew.getId(),
                crew.getName(),
                toSeoul(crew.getStartAt()),
                toSeoul(crew.getStartAt().minusMinutes(crew.getConfirmMinute())),
                crew.getConfirmMinute(),
                crew.getMannerscoreLimit(),
                crew.getMaxParticipants(),
                current,
                CrewSummaryResponse.toPace(crew.getGoalPaceSeconds()),
                RecruitmentStatus.of(current, crew.getMaxParticipants())
        );
        CourseInfo courseInfo = new CourseInfo(
                course.getId(),
                course.getName(),
                course.getDistanceMeters(),
                course.getThumbnailUrl()
        );
        List<ParticipantInfo> participantInfos = participants.stream()
                .map(p -> {
                    boolean isMe = p.memberId().equals(memberId);
                    return new ParticipantInfo(
                            p.nickname(),
                            Boolean.TRUE.equals(p.isHost()),
                            isMe,
                            !isMe && Boolean.TRUE.equals(p.blocked()),
                            p.mannerScore() != null ? p.mannerScore() : Mannerscore.BASE_SCORE);
                })
                .toList();
        return new CrewWaitingRoomResponse(toSeoul(now), crewInfo, courseInfo, participantInfos);
    }

    private static LocalDateTime toSeoul(OffsetDateTime time) {
        return time.atZoneSameInstant(SEOUL).toLocalDateTime();
    }
}
