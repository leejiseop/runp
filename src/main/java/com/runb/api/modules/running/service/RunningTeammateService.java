package com.runb.api.modules.running.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.dto.MannerEvaluation;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationRequest;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import com.runb.api.modules.mannerscore.repository.MannerscoreVoteRepository;
import com.runb.api.modules.mannerscore.service.MannerscoreVoteService;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberBlock;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.dto.TeammateBlockResponse;
import com.runb.api.modules.running.dto.TeammateEvaluationResponse;
import com.runb.api.modules.running.dto.TeammateResponse;
import com.runb.api.modules.running.repository.CrewSchedule;
import com.runb.api.modules.running.repository.RunningCrewScheduleRepository;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import com.runb.api.modules.running.repository.TeammateBlockRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 같이 뛴 팀원 목록·매너 평가·차단 (러닝 결과 화면용)
 * 매너 평가 API 는 대상을 회원 ID 로 받아서, 회원 ID 를 내보내지 않으려고 이 서비스가 중간에서 익명 키(targetKey)로 바꿔 준다.
 * - 평가 자체는 매너 평가 서비스(MannerscoreVoteService)를 그대로 호출한다. 규칙·에러(400·403·404·409)도 그쪽 그대로
 * - 매너 평가 쪽 코드는 호출·조회만 하고 바꾸지 않는다
 * - 차단은 member 모듈의 MemberBlock 을 그대로 저장·soft delete 한다 (차단 목록 API 에 그대로 나온다)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RunningTeammateService {

    // 같은 상대 재평가 금지 기간 — 매너 평가 서비스의 REEVALUATION_COOLDOWN(private)과 같은 값
    static final Duration REEVALUATION_COOLDOWN = Duration.ofDays(14);
    // 차단 실패 코드
    static final String SELF_BLOCK = "SELF_BLOCK";
    static final String ALREADY_BLOCKED = "ALREADY_BLOCKED";
    static final String BLOCK_NOT_FOUND = "BLOCK_NOT_FOUND";
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final RunningCrewScheduleRepository runningCrewScheduleRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final RunningRecordRepository runningRecordRepository;
    private final MannerscoreVoteRepository mannerscoreVoteRepository;
    private final MannerscoreVoteService mannerscoreVoteService;
    private final TeammateBlockRepository teammateBlockRepository;
    private final MemberRepository memberRepository;
    private final CrewRepository crewRepository;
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
        List<CrewParticipant> teammates = participants.stream()
                .filter(participant -> !memberIdOf(participant).equals(memberId))
                .toList();
        if (teammates.isEmpty()) {
            return List.of();
        }
        // 차단 여부는 팀원 수만큼 따로 묻지 않고 한 번에 조회한다
        Set<Long> blockedIds = Set.copyOf(teammateBlockRepository.findBlockedIds(memberId,
                teammates.stream().map(this::memberIdOf).toList()));
        return teammates.stream()
                .map(participant -> toTeammate(crewId, crew.getCourseId(), crewStartAt, memberId, participant, now,
                        blockedIds.contains(memberIdOf(participant))))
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
        Long targetId = findTargetId(participants, crewId, targetKey);

        MannerEvaluationResponse response =
                mannerscoreVoteService.evaluate(memberId, crewId, new MannerEvaluationRequest(targetId, evaluation));
        return new TeammateEvaluationResponse(targetKey, evaluation, response.nextEvaluableAt());
    }

    /**
     * 동료 차단: 이 모임과 함께 저장해서 차단 목록에 "함께 뛴 코스·날짜·닉네임"이 나온다
     * 요청자 회원 행을 잠가서 같은 사람의 차단·해제를 하나씩 처리한다 (동시에 두 번 눌러도 행이 하나만 생긴다)
     * 실패: 404(모임 없음·삭제, 맞는 키 없음 TARGET_PARTICIPANT_NOT_FOUND) · 403(참가자 아님) · 400 SELF_BLOCK · 409 ALREADY_BLOCKED
     */
    @Transactional
    public TeammateBlockResponse block(Long crewId, Long memberId, String targetKey) {
        Long targetId = findTeammate(crewId, memberId, targetKey);
        if (targetId.equals(memberId)) {
            throw new BadRequestException(SELF_BLOCK);
        }

        Member blocker = lockMember(memberId);
        if (teammateBlockRepository.findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(memberId, targetId).isPresent()) {
            throw new ConflictException(ALREADY_BLOCKED);
        }
        try {
            teammateBlockRepository.saveAndFlush(MemberBlock.builder()
                    .blocker(blocker)
                    .blocked(memberRepository.getReferenceById(targetId))
                    .crew(crewRepository.getReferenceById(crewId))
                    .build());
        } catch (DataIntegrityViolationException e) {
            // 잠금을 거치지 않는 다른 경로에서 먼저 들어간 차단 — 유일 제약(해제 안 한 행)이 막아 준다
            throw new ConflictException(ALREADY_BLOCKED);
        }
        return new TeammateBlockResponse(targetKey, true);
    }

    /**
     * 동료 차단 해제: 차단 중인 행을 soft delete (다시 차단하면 새 행이 생긴다)
     * 실패: 404(모임 없음·삭제, 맞는 키 없음, 차단 중 아님 BLOCK_NOT_FOUND) · 403(참가자 아님)
     */
    @Transactional
    public void unblock(Long crewId, Long memberId, String targetKey) {
        Long targetId = findTeammate(crewId, memberId, targetKey);
        lockMember(memberId);
        MemberBlock block = teammateBlockRepository.findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(memberId, targetId)
                .orElseThrow(() -> new NotFoundException(BLOCK_NOT_FOUND));
        block.delete();
    }

    // 삭제 안 된 모임의 참가자인지 확인하고, 이 모임 참가자 중 targetKey 에 맞는 회원 ID (나 포함)
    private Long findTeammate(Long crewId, Long memberId, String targetKey) {
        findActiveCrew(crewId);
        List<CrewParticipant> participants = activeParticipants(crewId);
        requireParticipant(participants, memberId);
        return findTargetId(participants, crewId, targetKey);
    }

    private Long findTargetId(List<CrewParticipant> participants, Long crewId, String targetKey) {
        return participants.stream()
                .map(this::memberIdOf)
                .filter(id -> teammateKeyCodec.matches(targetKey, crewId, id))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("TARGET_PARTICIPANT_NOT_FOUND"));
    }

    // 회원 행 쓰기 잠금 (member 모듈의 findByIdForUpdate 호출만). 트랜잭션이 끝날 때 풀린다
    private Member lockMember(Long memberId) {
        return memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
    }

    private TeammateResponse toTeammate(Long crewId, Long courseId, OffsetDateTime crewStartAt, Long memberId,
                                        CrewParticipant participant, OffsetDateTime now, boolean blocked) {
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
                recentVote.map(vote -> toSeoulTime(vote.getCreatedAt().plus(REEVALUATION_COOLDOWN))).orElse(null),
                blocked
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
