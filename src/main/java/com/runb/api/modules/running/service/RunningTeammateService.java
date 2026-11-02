package com.runb.api.modules.running.service;

import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationRequest;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import com.runb.api.modules.mannerscore.repository.MannerscoreVoteRepository;
import com.runb.api.modules.mannerscore.service.MannerscoreVoteService;
import com.runb.api.modules.running.dto.TeammateEvaluationResponse;
import com.runb.api.modules.running.dto.TeammateResponse;
import com.runb.api.modules.running.repository.CrewSchedule;
import com.runb.api.modules.running.repository.RunningCrewScheduleRepository;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 같이 뛴 팀원 목록과 매너 평가 (러닝 결과 화면용)
 * 매너 평가 API 는 대상을 회원 ID 로 받아서, 회원 ID 를 내보내지 않으려고 이 서비스가 중간에서 익명 키(targetKey)로 바꿔 준다.
 * - 평가 자체는 매너 평가 서비스(MannerscoreVoteService)를 그대로 호출한다. 규칙·에러(400·403·404·409)도 그쪽 그대로
 * - 매너 평가 쪽 코드는 호출·조회만 하고 바꾸지 않는다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RunningTeammateService {

    // 같은 상대 재평가 금지 기간 — 매너 평가 서비스의 REEVALUATION_COOLDOWN(private)과 같은 값
    static final Duration REEVALUATION_COOLDOWN = Duration.ofDays(14);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final RunningCrewScheduleRepository runningCrewScheduleRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final RunningRecordRepository runningRecordRepository;
    private final MannerscoreVoteRepository mannerscoreVoteRepository;
    private final MannerscoreVoteService mannerscoreVoteService;
    private final TeammateKeyCodec teammateKeyCodec;
    private final Clock clock;

    /**
     * 같이 뛴 팀원 목록 (나 제외, 참가 취소한 사람 제외, 참가 순서대로)
     * 실패: 404(모임 없음·삭제) · 403(참가자 아님·참가 취소)
     */
    public List<TeammateResponse> getTeammates(Long crewId, Long memberId) {
        CrewSchedule crew = findActiveCrew(crewId);
        List<CrewParticipant> participants = activeParticipants(crewId);
        requireParticipant(participants, memberId);

        OffsetDateTime crewStartAt = toCrewTime(crew);
        OffsetDateTime now = OffsetDateTime.now(clock);
        return participants.stream()
                .filter(participant -> !memberIdOf(participant).equals(memberId))
                .map(participant -> toTeammate(crewId, crew.getCourseId(), crewStartAt, memberId, participant, now))
                .toList();
    }

    /**
     * 팀원 평가: targetKey 를 회원 ID 로 바꿔서 매너 평가 서비스를 그대로 부른다
     * 실패: 404(모임 없음·삭제, 이 모임 참가자 중 맞는 키 없음) · 403(참가자 아님) · 그 외는 매너 평가 서비스 그대로
     *       (400 SELF_EVALUATION · 403 RUNNING_NOT_FINISHED · 409 2주 안 재평가 + data.nextEvaluableAt)
     */
    @Transactional
    public TeammateEvaluationResponse evaluate(Long crewId, Long memberId, String targetKey, MannerEvaluation evaluation) {
        findActiveCrew(crewId);
        List<CrewParticipant> participants = activeParticipants(crewId);
        requireParticipant(participants, memberId);

        // 나를 포함해서 찾는다 → 내 키로 평가하면 매너 평가 서비스가 SELF_EVALUATION(400)으로 알려준다
        Long targetId = participants.stream()
                .map(this::memberIdOf)
                .filter(id -> teammateKeyCodec.matches(targetKey, crewId, id))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("TARGET_PARTICIPANT_NOT_FOUND"));

        MannerEvaluationResponse response =
                mannerscoreVoteService.evaluate(memberId, crewId, new MannerEvaluationRequest(targetId, evaluation));
        return new TeammateEvaluationResponse(targetKey, evaluation, response.nextEvaluableAt());
    }

    private TeammateResponse toTeammate(Long crewId, Long courseId, OffsetDateTime crewStartAt, Long memberId,
                                        CrewParticipant participant, OffsetDateTime now) {
        Long targetId = memberIdOf(participant);
        // 매너 평가 서비스가 "러닝을 끝냈는지" 볼 때와 같은 조건 (같은 코스, 약속 시간 이후 종료, 저장된 기록)
        boolean finished = crewStartAt != null
                && runningRecordRepository.existsByMemberIdAndCourseIdAndEndedAtGreaterThanEqualAndDeletedAtIsNull(
                        targetId, courseId, crewStartAt);
        // 2주 안에 남긴 마지막 평가 (재평가 금지 확인과 같은 조회)
        Optional<MannerscoreVote> recentVote = mannerscoreVoteRepository
                .findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(memberId, targetId)
                .filter(vote -> vote.getCreatedAt() != null && vote.getCreatedAt().plus(REEVALUATION_COOLDOWN).isAfter(now));

        return new TeammateResponse(
                teammateKeyCodec.encode(crewId, targetId),
                participant.getRandomNickname(),
                finished,
                recentVote.map(vote -> Boolean.TRUE.equals(vote.getIsLike()) ? MannerEvaluation.LIKE : MannerEvaluation.DISLIKE)
                        .orElse(null),
                recentVote.map(vote -> toSeoulTime(vote.getCreatedAt().plus(REEVALUATION_COOLDOWN))).orElse(null)
        );
    }

    // 준비 정보와 같은 기준: 삭제된 모임은 404 (findSchedule 은 종료를 위해 삭제된 모임도 돌려준다)
    private CrewSchedule findActiveCrew(Long crewId) {
        return runningCrewScheduleRepository.findSchedule(crewId)
                .filter(schedule -> schedule.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("모임을 찾을 수 없습니다."));
    }

    private List<CrewParticipant> activeParticipants(Long crewId) {
        return crewParticipantRepository.findAllByCrewIdInJoinOrder(crewId).stream()
                .filter(participant -> participant.getCanceledAt() == null)
                .toList();
    }

    private void requireParticipant(List<CrewParticipant> participants, Long memberId) {
        boolean joined = participants.stream().anyMatch(participant -> memberIdOf(participant).equals(memberId));
        if (!joined) {
            throw new ForbiddenException("모임 참가자만 이용할 수 있습니다.");
        }
    }

    private Long memberIdOf(CrewParticipant participant) {
        return participant.getId().getMemberId();
    }

    private OffsetDateTime toCrewTime(CrewSchedule crew) {
        return crew.getStartAt() == null ? null : OffsetDateTime.ofInstant(crew.getStartAt(), clock.getZone());
    }

    private LocalDateTime toSeoulTime(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(SEOUL).toLocalDateTime();
    }
}
