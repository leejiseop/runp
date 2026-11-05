package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CrewParticipantServiceTest {

    private static final Long CREW_ID = 101L;
    private static final Long ME = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-30T12:00:00+09:00");
    // 참가 확정 마감 = 출발 30분 전 = 12:30
    private static final OffsetDateTime START_AT = NOW.plusHours(1);

    @Mock
    private CrewRepository crewRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private CrewCommentRepository crewCommentRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MannerscoreRepository mannerscoreRepository;
    @Mock
    private CrewNicknameGenerator crewNicknameGenerator;
    @Mock
    private OngoingCrewChecker ongoingCrewChecker;
    @Mock
    private Clock clock;

    @InjectMocks
    private CrewParticipantService crewParticipantService;

    private Crew crew(int maxParticipants, Integer mannerLimit) {
        return Crew.builder()
                .id(CREW_ID)
                .startAt(START_AT)
                .confirmMinute(30)
                .maxParticipants(maxParticipants)
                .mannerscoreLimit(mannerLimit)
                .build();
    }

    private CrewParticipant participant(Crew crew, Long memberId, boolean isHost, String nickname,
                                        int joinedMinutesAgo, OffsetDateTime canceledAt) {
        return CrewParticipant.builder()
                .crew(crew)
                .member(Member.builder().id(memberId).build())
                .isHost(isHost)
                .randomNickname(nickname)
                .joinedAt(NOW.minusMinutes(joinedMinutesAgo))
                .canceledAt(canceledAt)
                .build();
    }

    private void givenNow(OffsetDateTime now) {
        given(clock.instant()).willReturn(now.toInstant());
        given(clock.getZone()).willReturn(SEOUL);
    }

    private void givenCrew(Crew crew, List<CrewParticipant> records) {
        given(crewRepository.findActiveByIdForUpdate(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findAllByCrewIdInJoinOrder(CREW_ID)).willReturn(records);
    }

    @Nested
    @DisplayName("모임 참가")
    class Join {

        private void givenMemberCanJoin() {
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(Member.builder().id(ME).build()));
            given(ongoingCrewChecker.hasOngoingCrew(ME)).willReturn(false);
        }

        @Test
        @DisplayName("새로 참가하면 일반 참가자로 저장하고, 참가 후 인원과 닉네임을 돌려준다")
        void join_newParticipant() {
            Crew crew = crew(4, null);
            CrewParticipant host = participant(crew, 2L, true, "달리는 치타", 30, null);
            CrewParticipant left = participant(crew, 3L, false, "날쌘 토끼", 20, NOW.minusMinutes(10));
            givenCrew(crew, List.of(host, left));
            givenNow(NOW);
            givenMemberCanJoin();
            given(crewNicknameGenerator.pick(List.of("달리는 치타"), List.of("달리는 치타", "날쌘 토끼")))
                    .willReturn("질주하는 말");

            CrewJoinResponse response = crewParticipantService.join(CREW_ID, ME);

            assertThat(response).isEqualTo(new CrewJoinResponse(CREW_ID, "질주하는 말", 2, 4));
            ArgumentCaptor<CrewParticipant> saved = ArgumentCaptor.forClass(CrewParticipant.class);
            verify(crewParticipantRepository).save(saved.capture());
            assertThat(saved.getValue().getId().getMemberId()).isEqualTo(ME);
            assertThat(saved.getValue().getIsHost()).isFalse();
            assertThat(saved.getValue().getRandomNickname()).isEqualTo("질주하는 말");
            assertThat(saved.getValue().getJoinedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("나갔다가 다시 참가하면 기존 행을 다시 쓴다 (참가 시각 = 지금, 새 닉네임)")
        void join_rejoinReusesRecord() {
            Crew crew = crew(4, null);
            CrewParticipant host = participant(crew, 2L, true, "달리는 치타", 30, null);
            CrewParticipant mine = participant(crew, ME, false, "날쌘 토끼", 40, NOW.minusMinutes(5));
            givenCrew(crew, List.of(mine, host));
            givenNow(NOW);
            givenMemberCanJoin();
            given(crewNicknameGenerator.pick(List.of("달리는 치타"), List.of("날쌘 토끼", "달리는 치타")))
                    .willReturn("힘찬 늑대");

            CrewJoinResponse response = crewParticipantService.join(CREW_ID, ME);

            assertThat(response.nickname()).isEqualTo("힘찬 늑대");
            assertThat(response.currentParticipants()).isEqualTo(2);
            assertThat(mine.isActive()).isTrue();
            assertThat(mine.getRandomNickname()).isEqualTo("힘찬 늑대");
            assertThat(mine.getJoinedAt()).isEqualTo(NOW);
            assertThat(mine.getIsHost()).isFalse();
            verify(crewParticipantRepository, never()).save(any());
        }

        @Test
        @DisplayName("모임이 없거나 삭제됐으면 404 CREW_NOT_FOUND")
        void join_crewNotFound() {
            given(crewRepository.findActiveByIdForUpdate(CREW_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("CREW_NOT_FOUND");
        }

        @Test
        @DisplayName("이미 참가 중이면 마감·정원보다 먼저 ALREADY_JOINED")
        void join_alreadyJoinedFirst() {
            Crew crew = crew(1, null);
            givenCrew(crew, List.of(participant(crew, ME, true, "달리는 치타", 30, null)));

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("ALREADY_JOINED");
        }

        @Test
        @DisplayName("참가 확정 시간이 지나면 정원보다 먼저 RECRUITMENT_CLOSED")
        void join_recruitmentClosed() {
            Crew crew = crew(1, null);
            givenCrew(crew, List.of(participant(crew, 2L, true, "달리는 치타", 30, null)));
            givenNow(START_AT.minusMinutes(30)); // 마감 시각 정각부터 막는다

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("RECRUITMENT_CLOSED");
        }

        @Test
        @DisplayName("정원이 다 찼으면 매너점수보다 먼저 CREW_FULL")
        void join_crewFull() {
            Crew crew = crew(2, 150);
            givenCrew(crew, List.of(
                    participant(crew, 2L, true, "달리는 치타", 30, null),
                    participant(crew, 3L, false, "날쌘 토끼", 20, null)));
            givenNow(NOW);

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("CREW_FULL");
            verify(mannerscoreRepository, never()).findByMemberId(anyLong());
        }

        @Test
        @DisplayName("내 매너점수가 모임 제한보다 낮으면 403 MANNER_SCORE_TOO_LOW")
        void join_mannerScoreTooLow() {
            Crew crew = crew(4, 101);
            givenCrew(crew, List.of(participant(crew, 2L, true, "달리는 치타", 30, null)));
            givenNow(NOW);
            // 기록이 없으면 기본 100점 -> 101점 제한에 걸린다
            given(mannerscoreRepository.findByMemberId(ME)).willReturn(Optional.empty());

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessage("MANNER_SCORE_TOO_LOW");
            verify(ongoingCrewChecker, never()).hasOngoingCrew(anyLong());
        }

        @Test
        @DisplayName("매너점수가 제한과 같으면 참가할 수 있다")
        void join_mannerScoreEqualsLimit() {
            Crew crew = crew(4, 120);
            givenCrew(crew, List.of(participant(crew, 2L, true, "달리는 치타", 30, null)));
            givenNow(NOW);
            given(mannerscoreRepository.findByMemberId(ME))
                    .willReturn(Optional.of(Mannerscore.builder().score(120).build()));
            givenMemberCanJoin();
            given(crewNicknameGenerator.pick(any(), any())).willReturn("질주하는 말");

            assertThat(crewParticipantService.join(CREW_ID, ME).currentParticipants()).isEqualTo(2);
        }

        @Test
        @DisplayName("끝나지 않은 다른 모임에 참가 중이면 ALREADY_IN_OTHER_CREW (모임은 한 번에 하나만)")
        void join_alreadyInOtherCrew() {
            Crew crew = crew(4, null);
            givenCrew(crew, List.of(participant(crew, 2L, true, "달리는 치타", 30, null)));
            givenNow(NOW);
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(Member.builder().id(ME).build()));
            given(ongoingCrewChecker.hasOngoingCrew(ME)).willReturn(true);

            assertThatThrownBy(() -> crewParticipantService.join(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("ALREADY_IN_OTHER_CREW");
            verify(crewParticipantRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("모임 나가기")
    class Leave {

        @Test
        @DisplayName("일반 참가자가 나가면 참가 취소만 기록한다")
        void leave_participant() {
            Crew crew = crew(4, null);
            CrewParticipant host = participant(crew, 2L, true, "달리는 치타", 30, null);
            CrewParticipant me = participant(crew, ME, false, "날쌘 토끼", 20, null);
            givenCrew(crew, List.of(host, me));
            givenNow(NOW);

            crewParticipantService.leave(CREW_ID, ME);

            assertThat(me.getCanceledAt()).isEqualTo(NOW);
            assertThat(host.getIsHost()).isTrue();
            assertThat(crew.getDeletedAt()).isNull();
            verify(crewCommentRepository, never()).softDeleteAllByCrewId(anyLong(), any());
        }

        @Test
        @DisplayName("방장이 나가면 남은 사람 중 가장 먼저 들어온 사람이 방장이 된다")
        void leave_hostDelegatesToEarliest() {
            Crew crew = crew(4, null);
            CrewParticipant me = participant(crew, ME, true, "달리는 치타", 40, null);
            CrewParticipant leftBefore = participant(crew, 5L, false, "가벼운 사슴", 35, NOW.minusMinutes(1));
            CrewParticipant second = participant(crew, 3L, false, "날쌘 토끼", 30, null);
            CrewParticipant third = participant(crew, 4L, false, "질주하는 말", 20, null);
            // 저장소가 참가 순서대로 준다
            givenCrew(crew, new ArrayList<>(List.of(me, leftBefore, second, third)));
            givenNow(NOW);

            crewParticipantService.leave(CREW_ID, ME);

            assertThat(me.getCanceledAt()).isEqualTo(NOW);
            assertThat(me.getIsHost()).isFalse();
            assertThat(leftBefore.getIsHost()).isFalse(); // 이미 나간 사람은 위임 대상이 아니다
            assertThat(second.getIsHost()).isTrue();
            assertThat(third.getIsHost()).isFalse();
            assertThat(crew.getDeletedAt()).isNull();
        }

        @Test
        @DisplayName("마지막 남은 사람이 나가면 모임과 댓글을 삭제한다")
        void leave_lastParticipantDeletesCrew() {
            Crew crew = crew(4, null);
            CrewParticipant me = participant(crew, ME, true, "달리는 치타", 40, null);
            CrewParticipant left = participant(crew, 3L, false, "날쌘 토끼", 30, NOW.minusMinutes(1));
            givenCrew(crew, List.of(me, left));
            givenNow(NOW);

            crewParticipantService.leave(CREW_ID, ME);

            assertThat(me.getCanceledAt()).isEqualTo(NOW);
            assertThat(crew.getDeletedAt()).isNotNull();
            verify(crewCommentRepository).softDeleteAllByCrewId(CREW_ID, NOW);
        }

        @Test
        @DisplayName("모임이 없거나 삭제됐으면 404 CREW_NOT_FOUND")
        void leave_crewNotFound() {
            given(crewRepository.findActiveByIdForUpdate(CREW_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> crewParticipantService.leave(CREW_ID, ME))
                    .isInstanceOf(NotFoundException.class)
                    .hasMessage("CREW_NOT_FOUND");
        }

        @Test
        @DisplayName("참가자가 아니면(이미 나간 경우 포함) 403 NOT_CREW_PARTICIPANT")
        void leave_notParticipant() {
            Crew crew = crew(4, null);
            givenCrew(crew, List.of(
                    participant(crew, 2L, true, "달리는 치타", 30, null),
                    participant(crew, ME, false, "날쌘 토끼", 20, NOW.minusMinutes(1))));

            assertThatThrownBy(() -> crewParticipantService.leave(CREW_ID, ME))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessage("NOT_CREW_PARTICIPANT");
        }

        @Test
        @DisplayName("참가 확정 시간이 지나면 409 CONFIRM_DEADLINE_PASSED")
        void leave_confirmDeadlinePassed() {
            Crew crew = crew(4, null);
            CrewParticipant me = participant(crew, ME, false, "날쌘 토끼", 20, null);
            givenCrew(crew, List.of(participant(crew, 2L, true, "달리는 치타", 30, null), me));
            givenNow(START_AT.minusMinutes(30));

            assertThatThrownBy(() -> crewParticipantService.leave(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("CONFIRM_DEADLINE_PASSED");
            assertThat(me.isActive()).isTrue();
        }

        @Test
        @DisplayName("출발 시각이 지났으면 409 CREW_ALREADY_STARTED")
        void leave_alreadyStarted() {
            Crew crew = crew(4, null);
            givenCrew(crew, List.of(participant(crew, ME, true, "달리는 치타", 30, null)));
            givenNow(START_AT);

            assertThatThrownBy(() -> crewParticipantService.leave(CREW_ID, ME))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("CREW_ALREADY_STARTED");
            assertThat(crew.getDeletedAt()).isNull();
        }
    }

    @Nested
    @DisplayName("회원 탈퇴 시 전체 나가기")
    class LeaveAllOnWithdraw {

        private static final Long OTHER_CREW_ID = 202L;

        private Crew crewAt(Long crewId, OffsetDateTime startAt) {
            return Crew.builder().id(crewId).startAt(startAt).confirmMinute(30).maxParticipants(4).build();
        }

        private void givenJoinedCrews(List<Crew> crews, List<CrewParticipant> records) {
            given(crewRepository.findJoinedCrewsForUpdate(ME)).willReturn(crews);
            given(crewParticipantRepository.findAllByCrewIdsInJoinOrder(crews.stream().map(Crew::getId).toList()))
                    .willReturn(records);
        }

        @Test
        @DisplayName("참가 중인 모임이 없으면 다른 조회나 삭제를 하지 않는다")
        void noJoinedCrews() {
            given(crewRepository.findJoinedCrewsForUpdate(ME)).willReturn(List.of());

            crewParticipantService.leaveAllOnWithdraw(ME);

            verify(crewParticipantRepository, never()).findAllByCrewIdsInJoinOrder(any());
            verify(crewCommentRepository, never()).softDeleteAllByCrewIdIn(any(), any());
        }

        @Test
        @DisplayName("방장이면 나가기와 같이 가장 먼저 들어온 사람에게 넘기고, 이미 나간 사람은 대상이 아니다")
        void hostDelegatesToEarliest() {
            Crew crew = crewAt(CREW_ID, START_AT);
            CrewParticipant me = participant(crew, ME, true, "달리는 치타", 40, null);
            CrewParticipant leftBefore = participant(crew, 5L, false, "가벼운 사슴", 35, NOW.minusMinutes(1));
            CrewParticipant second = participant(crew, 3L, false, "날쌘 토끼", 30, null);
            CrewParticipant third = participant(crew, 4L, false, "질주하는 말", 20, null);
            givenJoinedCrews(List.of(crew), List.of(me, leftBefore, second, third));
            givenNow(NOW);

            crewParticipantService.leaveAllOnWithdraw(ME);

            assertThat(me.getCanceledAt()).isEqualTo(NOW);
            assertThat(me.getIsHost()).isFalse();
            assertThat(leftBefore.getIsHost()).isFalse();
            assertThat(second.getIsHost()).isTrue();
            assertThat(third.getIsHost()).isFalse();
            assertThat(crew.getDeletedAt()).isNull();
            verify(crewCommentRepository, never()).softDeleteAllByCrewIdIn(any(), any());
        }

        @Test
        @DisplayName("참가 확정 시간이 지났어도 나가고, 혼자 있던 모임만 댓글과 함께 삭제한다")
        void afterConfirmDeadline() {
            OffsetDateTime deadlinePassed = NOW.plusMinutes(10); // 출발 10분 전 (참가 확정 30분 전)
            Crew solo = crewAt(CREW_ID, deadlinePassed);
            Crew shared = crewAt(OTHER_CREW_ID, deadlinePassed.plusHours(4));
            CrewParticipant meInSolo = participant(solo, ME, true, "달리는 치타", 40, null);
            CrewParticipant meInShared = participant(shared, ME, false, "날쌘 토끼", 30, null);
            CrewParticipant host = participant(shared, 2L, true, "질주하는 말", 50, null);
            givenJoinedCrews(List.of(solo, shared), List.of(host, meInSolo, meInShared));
            givenNow(NOW);

            crewParticipantService.leaveAllOnWithdraw(ME);

            assertThat(meInSolo.isActive()).isFalse();
            assertThat(solo.getDeletedAt()).isNotNull();
            assertThat(meInShared.isActive()).isFalse();
            assertThat(host.getIsHost()).isTrue();
            assertThat(shared.getDeletedAt()).isNull();
            verify(crewCommentRepository).softDeleteAllByCrewIdIn(List.of(CREW_ID), NOW);
        }

        @Test
        @DisplayName("이미 출발한 모임에서도 나간다 (방장이면 위임, 혼자면 삭제)")
        void afterStart() {
            OffsetDateTime started = NOW.minusHours(1);
            Crew solo = crewAt(CREW_ID, started);
            Crew shared = crewAt(OTHER_CREW_ID, started.minusHours(4));
            CrewParticipant meInSolo = participant(solo, ME, true, "달리는 치타", 400, null);
            CrewParticipant meInShared = participant(shared, ME, true, "날쌘 토끼", 500, null);
            CrewParticipant other = participant(shared, 2L, false, "질주하는 말", 450, null);
            givenJoinedCrews(List.of(solo, shared), List.of(meInShared, other, meInSolo));
            givenNow(NOW);

            crewParticipantService.leaveAllOnWithdraw(ME);

            assertThat(meInSolo.isActive()).isFalse();
            assertThat(solo.getDeletedAt()).isNotNull();
            assertThat(meInShared.isActive()).isFalse();
            assertThat(other.getIsHost()).isTrue();
            assertThat(shared.getDeletedAt()).isNull();
            verify(crewCommentRepository).softDeleteAllByCrewIdIn(List.of(CREW_ID), NOW);
        }

        @Test
        @DisplayName("잠금을 기다리는 사이 직접 나간 모임은 건너뛴다")
        void alreadyLeftWhileWaitingForLock() {
            Crew crew = crewAt(CREW_ID, START_AT);
            CrewParticipant host = participant(crew, 2L, true, "달리는 치타", 40, null);
            CrewParticipant me = participant(crew, ME, false, "날쌘 토끼", 30, NOW.minusMinutes(1));
            givenJoinedCrews(List.of(crew), List.of(host, me));
            givenNow(NOW);

            crewParticipantService.leaveAllOnWithdraw(ME);

            assertThat(me.getCanceledAt()).isEqualTo(NOW.minusMinutes(1));
            assertThat(host.getIsHost()).isTrue();
            assertThat(crew.getDeletedAt()).isNull();
        }
    }
}
