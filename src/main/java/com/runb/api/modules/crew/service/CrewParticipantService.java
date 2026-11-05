package com.runb.api.modules.crew.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.dto.CrewJoinResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 모임 참가, 모임 나가기, 회원 탈퇴 시 전체 나가기
 * 모두 모임 행을 잠근 상태(FOR UPDATE)에서 "확인 -> 변경"을 한 트랜잭션으로 처리한다
 * - 마지막 한 자리에 두 명이 동시에 참가해도 정원을 넘지 않고 닉네임도 겹치지 않는다 (늦게 온 사람은 CREW_FULL)
 * - 마지막 남은 사람이 나가는 순간 다른 사람이 참가해도 "방장 없는 모임"이나 "삭제된 모임의 참가자"가 생기지 않는다
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CrewParticipantService {

    private final CrewRepository crewRepository;
    private final CrewParticipantRepository crewParticipantRepository;
    private final CrewCommentRepository crewCommentRepository;
    private final MemberRepository memberRepository;
    private final MannerscoreRepository mannerscoreRepository;
    private final CrewNicknameGenerator crewNicknameGenerator;
    private final OngoingCrewChecker ongoingCrewChecker;
    private final Clock clock;

    /**
     * 모임 참가
     * 여러 조건에 걸리면 이 순서로 먼저 걸린 에러를 준다 (노션 명세)
     * 404 CREW_NOT_FOUND -> ALREADY_JOINED -> RECRUITMENT_CLOSED -> CREW_FULL -> MANNER_SCORE_TOO_LOW -> ALREADY_IN_OTHER_CREW
     * ALREADY_IN_OTHER_CREW: 끝나지 않은 다른 모임에 참가 중 (모임은 한 번에 하나만. 그 모임을 완주하면 바로, 아니면 약속 + 4시간 뒤에 풀림)
     * 나갔다가 다시 참가하면 기존 참가 행을 다시 쓴다 (참가 시각 = 지금, 새 닉네임 -> 대기화면 맨 뒤)
     * 차단한 사용자가 있는 모임도 참가할 수 있다 (목록·대기화면에서 경고만 표시)
     */
    @Transactional
    public CrewJoinResponse join(Long crewId, Long memberId) {
        Crew crew = findCrewForUpdate(crewId);

        // 나간 사람을 포함한 참가 기록 전체. 모임 잠금 뒤에 읽어서 앞 요청의 변경이 반영된 상태다
        List<CrewParticipant> records = crewParticipantRepository.findAllByCrewIdInJoinOrder(crewId);
        Optional<CrewParticipant> myRecord = records.stream()
                .filter(p -> p.getId().getMemberId().equals(memberId))
                .findFirst();
        if (myRecord.filter(CrewParticipant::isActive).isPresent()) {
            throw new ConflictException("ALREADY_JOINED");
        }

        // 참가 확정 시간(출발 confirmMinute 분 전)이 지나면 모집 종료. 이미 출발한 모임도 여기서 걸린다
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (!now.isBefore(confirmDeadline(crew))) {
            throw new ConflictException("RECRUITMENT_CLOSED");
        }

        List<String> currentNicknames = records.stream()
                .filter(CrewParticipant::isActive)
                .map(CrewParticipant::getRandomNickname)
                .toList();
        if (currentNicknames.size() >= crew.getMaxParticipants()) {
            throw new ConflictException("CREW_FULL");
        }

        validateMannerScore(memberId, crew.getMannerscoreLimit());

        // 같은 회원이 두 모임에 동시에 참가해도 둘 다 들어가지 않도록 회원 행도 잠근다
        // (잠금 순서는 항상 모임·코스 -> 회원이라 교착이 생기지 않는다)
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
        // 모임은 한 번에 하나만: 참가 중인 모임을 완주했거나 그 모임의 약속 + 4시간이 지나야 참가할 수 있다
        if (ongoingCrewChecker.hasOngoingCrew(memberId)) {
            throw new ConflictException("ALREADY_IN_OTHER_CREW");
        }

        List<String> usedNicknames = records.stream().map(CrewParticipant::getRandomNickname).toList();
        String nickname = crewNicknameGenerator.pick(currentNicknames, usedNicknames);
        // 정상이라면 참가자가 0명인 모임은 삭제되어 있지만, 혹시 남아 있으면 들어온 사람이 방장이 된다
        boolean becomesHost = currentNicknames.isEmpty();

        if (myRecord.isPresent()) {
            CrewParticipant participant = myRecord.get();
            participant.rejoin(nickname, now);
            if (becomesHost) {
                participant.becomeHost();
            }
        } else {
            crewParticipantRepository.save(CrewParticipant.builder()
                    .crew(crew)
                    .member(member)
                    .isHost(becomesHost)
                    .randomNickname(nickname)
                    .joinedAt(now)
                    .build());
        }

        return new CrewJoinResponse(crew.getId(), nickname, currentNicknames.size() + 1, crew.getMaxParticipants());
    }

    /**
     * 모임 나가기
     * 404 CREW_NOT_FOUND -> 403 NOT_CREW_PARTICIPANT -> 409 CREW_ALREADY_STARTED -> 409 CONFIRM_DEADLINE_PASSED
     * - 일반 참가자: 참가자 목록에서만 빠진다 (참가 행은 남기고 canceledAt 기록. 댓글 닉네임을 계속 보여주기 위해)
     * - 방장: 남은 사람 중 가장 먼저 들어온 사람(참가 시각, 같으면 회원 ID 순)에게 방장을 넘긴다
     * - 남은 사람이 0명: 모임과 그 댓글을 soft delete 한다 (이후 조회하면 404)
     * 정원이 차 있던 모임은 인원이 줄어 모집 상태가 다시 RECRUITING 이 된다 (모집 상태는 조회 때 인원으로 계산)
     */
    @Transactional
    public void leave(Long crewId, Long memberId) {
        Crew crew = findCrewForUpdate(crewId);

        List<CrewParticipant> activeParticipants = crewParticipantRepository.findAllByCrewIdInJoinOrder(crewId).stream()
                .filter(CrewParticipant::isActive)
                .toList();
        CrewParticipant me = activeParticipants.stream()
                .filter(p -> p.getId().getMemberId().equals(memberId))
                .findFirst()
                .orElseThrow(() -> new ForbiddenException("NOT_CREW_PARTICIPANT"));

        OffsetDateTime now = OffsetDateTime.now(clock);
        if (!now.isBefore(crew.getStartAt())) {
            throw new ConflictException("CREW_ALREADY_STARTED");
        }
        if (!now.isBefore(confirmDeadline(crew))) {
            throw new ConflictException("CONFIRM_DEADLINE_PASSED");
        }

        if (cancelParticipation(crew, me, activeParticipants, now)) {
            crewCommentRepository.softDeleteAllByCrewId(crewId, now);
        }
    }

    /**
     * 회원 탈퇴: 참가 중인 모든 모임에서 나간다
     * 방장 위임과 남은 사람이 없을 때의 모임·댓글 삭제는 모임 나가기와 같다
     * 나가기와 달리 출발·참가 확정 마감 시각을 확인하지 않는다 (마감이 지났거나 이미 출발한 모임이 있어도 탈퇴는 성공해야 한다)
     * 지난 모임이 쌓여 있을 수 있어서 모임 잠금·참가 기록 조회·댓글 삭제를 모임 수와 관계없이 한 번씩만 실행한다
     * 탈퇴 트랜잭션에 합류하므로 여기서 실패하면 탈퇴도 함께 취소된다
     */
    @Transactional
    public void leaveAllOnWithdraw(Long memberId) {
        List<Crew> crews = crewRepository.findJoinedCrewsForUpdate(memberId);
        if (crews.isEmpty()) {
            return;
        }

        Map<Long, List<CrewParticipant>> activeByCrewId = crewParticipantRepository
                .findAllByCrewIdsInJoinOrder(crews.stream().map(Crew::getId).toList()).stream()
                .filter(CrewParticipant::isActive)
                .collect(Collectors.groupingBy(p -> p.getId().getCrewId()));

        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Long> deletedCrewIds = new ArrayList<>();
        for (Crew crew : crews) {
            List<CrewParticipant> activeParticipants = activeByCrewId.getOrDefault(crew.getId(), List.of());
            // 잠금을 기다리는 사이 직접 나간 모임이면 없을 수 있다
            Optional<CrewParticipant> me = activeParticipants.stream()
                    .filter(p -> p.getId().getMemberId().equals(memberId))
                    .findFirst();
            if (me.isPresent() && cancelParticipation(crew, me.get(), activeParticipants, now)) {
                deletedCrewIds.add(crew.getId());
            }
        }
        if (!deletedCrewIds.isEmpty()) {
            crewCommentRepository.softDeleteAllByCrewIdIn(deletedCrewIds, now);
        }
    }

    // 참가 취소 + 방장이었으면 위임. 남은 사람이 없으면 모임을 삭제하고 true 를 돌려준다 (댓글 삭제는 부르는 쪽에서)
    private boolean cancelParticipation(Crew crew, CrewParticipant me, List<CrewParticipant> activeParticipants,
                                        OffsetDateTime now) {
        boolean wasHost = Boolean.TRUE.equals(me.getIsHost());
        me.cancel(now);

        List<CrewParticipant> remaining = activeParticipants.stream().filter(p -> p != me).toList();
        if (remaining.isEmpty()) {
            crew.delete();
            return true;
        }
        if (wasHost) {
            remaining.getFirst().becomeHost();
        }
        return false;
    }

    private Crew findCrewForUpdate(Long crewId) {
        return crewRepository.findActiveByIdForUpdate(crewId)
                .orElseThrow(() -> new NotFoundException("CREW_NOT_FOUND"));
    }

    // 참가 확정 마감 시각 = 출발 confirmMinute 분 전 (대기화면의 confirmDeadline 과 같은 기준)
    private static OffsetDateTime confirmDeadline(Crew crew) {
        return crew.getStartAt().minusMinutes(crew.getConfirmMinute());
    }

    // 매너점수 기록이 없는 회원은 기본 점수(100점)로 본다. 모임 제한이 없으면(null) 검사하지 않는다
    private void validateMannerScore(Long memberId, Integer mannerLimit) {
        if (mannerLimit == null) {
            return;
        }
        int myScore = mannerscoreRepository.findByMemberId(memberId)
                .map(Mannerscore::getScore)
                .orElse(Mannerscore.BASE_SCORE);
        if (myScore < mannerLimit) {
            throw new ForbiddenException("MANNER_SCORE_TOO_LOW");
        }
    }
}
