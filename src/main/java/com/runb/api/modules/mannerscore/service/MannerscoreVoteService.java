package com.runb.api.modules.mannerscore.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationCooldownResponse;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationRequest;
import com.runb.api.modules.mannerscore.dto.MannerEvaluationResponse;
import com.runb.api.modules.mannerscore.entity.MannerscoreVote;
import com.runb.api.modules.mannerscore.repository.MannerscoreVoteRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.running.repository.RunningRecordRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 매너 점수 평가 (함께 뛴 러너에게 좋아요/싫어요)
 * 여기서는 평가와 랜덤 반영 시각(1~2일 뒤)만 저장하고, 점수 반영은 MannerscoreScheduler 가 한다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MannerscoreVoteService {

    // 같은 상대를 다시 평가할 수 있을 때까지의 기간 (명세: 2주)
    private static final Duration REEVALUATION_COOLDOWN = Duration.ofDays(14);
    // 반영 시각(applies_at)을 정하는 랜덤 범위
    private static final Duration MIN_APPLY_DELAY = Duration.ofDays(1);
    private static final Duration MAX_APPLY_DELAY = Duration.ofDays(2);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final MannerscoreVoteRepository mannerscoreVoteRepository;
    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final MemberRepository memberRepository;
    private final RunningRecordRepository runningRecordRepository;

    /**
     * 매너 평가
     *
     * 평가 조건 (명세)
     * - 본인은 평가할 수 없다 (400)
     * - 모임과 평가 대상(이 모임 참가자)이 있어야 한다 (404)
     * - 요청자가 이 모임 참가자여야 하고, 요청자와 대상 모두 이 모임 러닝을 종료했어야 한다 (403)
     * - 같은 상대는 2주 안에 다시 평가할 수 없다 (409, data.nextEvaluableAt 로 가능 시각 안내)
     *
     * @param voterId 평가하는 회원 (로그인한 회원, 컨트롤러에서 @AuthenticationPrincipal 로 받는다)
     */
    @Transactional
    public MannerEvaluationResponse evaluate(Long voterId, Long crewId, MannerEvaluationRequest request) {
        Long targetId = request.targetParticipantId();

        // 1. 본인 평가
        if (Objects.equals(voterId, targetId)) {
            throw new BadRequestException("SELF_EVALUATION");
        }

        // 2. 모임과 평가하는 회원
        //    회원을 FOR UPDATE 로 잠가서, 같은 회원의 동시 요청이 2주 재평가 금지 확인을 함께 통과하지 못하게 한다
        Crew crew = findCrew(crewId);
        Member voter = memberRepository.findByIdForUpdate(voterId)
                .orElseThrow(() -> new NotFoundException("MEMBER_NOT_FOUND"));

        // 3. 둘 다 이 모임 참가자인지 (참가 취소한 사람은 제외)
        if (!isParticipant(crewId, voterId)) {
            throw new ForbiddenException("NOT_CREW_PARTICIPANT");
        }
        if (!isParticipant(crewId, targetId)) {
            throw new NotFoundException("TARGET_PARTICIPANT_NOT_FOUND");
        }

        // 4. 둘 다 이 모임 러닝을 종료했는지
        if (!hasFinishedRunning(crew, voterId) || !hasFinishedRunning(crew, targetId)) {
            throw new ForbiddenException("RUNNING_NOT_FINISHED");
        }

        // 5. 2주 안에 이미 평가한 상대인지
        mannerscoreVoteRepository.findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(voterId, targetId)
                .map(lastVote -> lastVote.getCreatedAt().plus(REEVALUATION_COOLDOWN))
                .filter(nextEvaluableAt -> nextEvaluableAt.isAfter(OffsetDateTime.now()))
                .ifPresent(nextEvaluableAt -> {
                    throw new ConflictException("2주 안에 이미 평가한 상대입니다.",
                            new MannerEvaluationCooldownResponse(toSeoulTime(nextEvaluableAt)));
                });

        // 6. 평가 저장 (대상 회원은 참가자 FK 로 존재가 보장되므로 조회 없이 참조만 건다)
        MannerscoreVote vote = mannerscoreVoteRepository.save(MannerscoreVote.builder()
                .voter(voter)
                .target(memberRepository.getReferenceById(targetId))
                .isLike(request.evaluation().isLike())
                .appliesAt(randomAppliesAt())
                .build());

        return new MannerEvaluationResponse(crewId, targetId,
                toSeoulTime(vote.getCreatedAt().plus(REEVALUATION_COOLDOWN)));
    }

    /**
     * 삭제되지 않은 모임. 없으면 404
     */
    private Crew findCrew(Long crewId) {
        return crewRepository.findById(crewId)
                .filter(crew -> crew.getDeletedAt() == null)
                .orElseThrow(() -> new NotFoundException("CREW_NOT_FOUND"));
    }

    private boolean isParticipant(Long crewId, Long memberId) {
        return crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(crewId, memberId);
    }

    /**
     * 러닝 기록에는 모임 ID가 없어서, 모임 코스에서 모임 시작 시각 이후에 종료한 기록이 있으면 종료한 것으로 본다
     */
    private boolean hasFinishedRunning(Crew crew, Long memberId) {
        if (crew.getStartAt() == null) {
            return false;
        }
        return runningRecordRepository.existsByMemberIdAndCourseIdAndEndedAtGreaterThanEqualAndDeletedAtIsNull(
                memberId, crew.getCourse().getId(), crew.getStartAt());
    }

    /**
     * 점수에 반영되는 시각: 지금 + 1~2일 사이 랜덤 (초 단위)
     * 평가마다 반영 시각이 흩어져서, 점수가 바뀐 시점으로 누가 평가했는지 추측하기 어렵게 한다
     */
    private OffsetDateTime randomAppliesAt() {
        long delaySeconds = ThreadLocalRandom.current()
                .nextLong(MIN_APPLY_DELAY.toSeconds(), MAX_APPLY_DELAY.toSeconds() + 1);
        return OffsetDateTime.now().plusSeconds(delaySeconds);
    }

    // 응답에는 +09:00 없이 한국 시간 그대로 내려준다 (예: 2026-11-04T18:30:00)
    private LocalDateTime toSeoulTime(OffsetDateTime dateTime) {
        return dateTime.atZoneSameInstant(SEOUL).toLocalDateTime().truncatedTo(ChronoUnit.SECONDS);
    }
}
