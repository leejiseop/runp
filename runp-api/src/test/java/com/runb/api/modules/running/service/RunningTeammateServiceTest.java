package com.runb.api.modules.running.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.entity.Crew;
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
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class RunningTeammateServiceTest {

    private static final Long CREW_ID = 102L;
    private static final Long COURSE_ID = 7L;
    private static final Long ME = 101L;
    private static final Long MATE = 103L;      // 같이 뛴 팀원
    private static final Long CANCELED = 104L;  // 참가를 취소한 사람
    private static final OffsetDateTime CREW_START_AT = OffsetDateTime.parse("2026-11-01T07:00:00+09:00");
    private static final OffsetDateTime NOW = CREW_START_AT.plusHours(2);

    @Mock
    private RunningCrewScheduleRepository runningCrewScheduleRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private RunningRecordRepository runningRecordRepository;
    @Mock
    private MannerscoreVoteRepository mannerscoreVoteRepository;
    @Mock
    private MannerscoreVoteService mannerscoreVoteService;
    @Mock
    private TeammateBlockRepository teammateBlockRepository;
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private CrewRepository crewRepository;

    private final TeammateKeyCodec codec = new TeammateKeyCodec("test-secret-for-teammate-key-0123456789");
    private RunningTeammateService service;
    private Crew crew;

    @BeforeEach
    void setUp() {
        service = new RunningTeammateService(runningCrewScheduleRepository, crewParticipantRepository, runningRecordRepository,
                mannerscoreVoteRepository, mannerscoreVoteService, teammateBlockRepository, memberRepository, crewRepository,
                codec, Clock.fixed(NOW.toInstant(), NOW.getOffset()));
        crew = Crew.builder().id(CREW_ID).build();
    }

    private CrewParticipant participant(Long memberId, String nickname, OffsetDateTime canceledAt) {
        return CrewParticipant.builder()
                .crew(crew).member(Member.builder().id(memberId).build()).isHost(false).randomNickname(nickname)
                .joinedAt(CREW_START_AT.minusDays(1)).canceledAt(canceledAt)
                .build();
    }

    private void givenCrew(OffsetDateTime deletedAt) {
        given(runningCrewScheduleRepository.findSchedule(CREW_ID)).willReturn(Optional.of(new CrewSchedule() {
            public Long getCourseId() { return COURSE_ID; }
            public Instant getStartAt() { return CREW_START_AT.toInstant(); }
            public Double getStartLatitude() { return 37.51; }
            public Double getStartLongitude() { return 127.1; }
            public Double getEndLatitude() { return 37.52; }
            public Double getEndLongitude() { return 127.1; }
            public Instant getDeletedAt() { return deletedAt == null ? null : deletedAt.toInstant(); }
        }));
    }

    // 나 · 팀원 · 참가 취소한 사람
    private void givenParticipants() {
        given(crewParticipantRepository.findAllByCrewIdInJoinOrder(CREW_ID)).willReturn(List.of(
                participant(ME, "달리는 치타", null),
                participant(MATE, "느긋한 거북", null),
                participant(CANCELED, "떠난 토끼", CREW_START_AT.minusHours(3))));
    }

    private MannerscoreVote vote(boolean isLike, OffsetDateTime createdAt) {
        MannerscoreVote vote = MannerscoreVote.builder().isLike(isLike).build();
        ReflectionTestUtils.setField(vote, "createdAt", createdAt);
        return vote;
    }

    @Nested
    @DisplayName("팀원 목록")
    class Teammates {

        @Test
        @DisplayName("나와 참가 취소한 사람을 빼고, 익명 키·닉네임·러닝 종료 여부를 준다")
        void list() {
            givenCrew(null);
            givenParticipants();
            given(runningRecordRepository.existsByMemberIdAndCourseIdAndEndedAtGreaterThanEqualAndDeletedAtIsNull(
                    MATE, COURSE_ID, CREW_START_AT)).willReturn(true);

            List<TeammateResponse> teammates = service.getTeammates(CREW_ID, ME);

            assertThat(teammates)
                    .extracting(TeammateResponse::targetKey, TeammateResponse::nickname, TeammateResponse::finished,
                            TeammateResponse::myEvaluation, TeammateResponse::nextEvaluableAt, TeammateResponse::isBlocked)
                    .containsExactly(tuple(codec.encode(CREW_ID, MATE), "느긋한 거북", true, null, null, false));
        }

        @Test
        @DisplayName("내가 차단 중인 팀원은 isBlocked = true (팀원 전체를 한 번에 조회)")
        void blockedTeammate() {
            givenCrew(null);
            givenParticipants();
            given(teammateBlockRepository.findBlockedIds(ME, List.of(MATE))).willReturn(List.of(MATE));

            assertThat(service.getTeammates(CREW_ID, ME).getFirst().isBlocked()).isTrue();
        }

        @Test
        @DisplayName("아직 러닝을 끝내지 않은 팀원은 finished = false")
        void notFinished() {
            givenCrew(null);
            givenParticipants();

            assertThat(service.getTeammates(CREW_ID, ME).getFirst().finished()).isFalse();
        }

        @Test
        @DisplayName("2주 안에 남긴 평가는 myEvaluation 과 다시 평가할 수 있는 시각으로 보여준다")
        void recentEvaluation() {
            givenCrew(null);
            givenParticipants();
            OffsetDateTime votedAt = NOW.minusDays(1);
            given(mannerscoreVoteRepository.findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(ME, MATE))
                    .willReturn(Optional.of(vote(false, votedAt)));

            TeammateResponse mate = service.getTeammates(CREW_ID, ME).getFirst();

            assertThat(mate.myEvaluation()).isEqualTo(MannerEvaluation.DISLIKE);
            // 평가 시각(10/31 09:00 KST) + 14일
            assertThat(mate.nextEvaluableAt()).isEqualTo(LocalDateTime.of(2026, 11, 14, 9, 0));
        }

        @Test
        @DisplayName("2주가 지난 평가는 다시 평가할 수 있어서 보여주지 않는다")
        void oldEvaluation() {
            givenCrew(null);
            givenParticipants();
            given(mannerscoreVoteRepository.findFirstByVoterIdAndTargetIdAndDeletedAtIsNullOrderByCreatedAtDesc(ME, MATE))
                    .willReturn(Optional.of(vote(true, NOW.minusDays(15))));

            TeammateResponse mate = service.getTeammates(CREW_ID, ME).getFirst();

            assertThat(mate.myEvaluation()).isNull();
            assertThat(mate.nextEvaluableAt()).isNull();
        }

        @Test
        @DisplayName("참가자가 아니거나 참가를 취소했으면 403")
        void notParticipant() {
            givenCrew(null);
            givenParticipants();

            assertThatThrownBy(() -> service.getTeammates(CREW_ID, CANCELED)).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> service.getTeammates(CREW_ID, 999L)).isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("모임이 없거나 삭제됐으면 404")
        void crewNotFound() {
            given(runningCrewScheduleRepository.findSchedule(CREW_ID)).willReturn(Optional.empty());
            assertThatThrownBy(() -> service.getTeammates(CREW_ID, ME)).isInstanceOf(NotFoundException.class);

            givenCrew(CREW_START_AT.plusHours(4));
            assertThatThrownBy(() -> service.getTeammates(CREW_ID, ME)).isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("팀원 평가")
    class Evaluate {

        @Test
        @DisplayName("익명 키를 회원 ID 로 바꿔 매너 평가 서비스를 그대로 부르고, 응답에는 키만 돌려준다")
        void evaluate() {
            givenCrew(null);
            givenParticipants();
            LocalDateTime nextEvaluableAt = LocalDateTime.of(2026, 11, 15, 9, 0);
            given(mannerscoreVoteService.evaluate(eq(ME), eq(CREW_ID), any()))
                    .willReturn(new MannerEvaluationResponse(CREW_ID, MATE, nextEvaluableAt));
            String key = codec.encode(CREW_ID, MATE);

            TeammateEvaluationResponse response = service.evaluate(CREW_ID, ME, key, MannerEvaluation.LIKE);

            ArgumentCaptor<MannerEvaluationRequest> request = ArgumentCaptor.forClass(MannerEvaluationRequest.class);
            verify(mannerscoreVoteService).evaluate(eq(ME), eq(CREW_ID), request.capture());
            assertThat(request.getValue().targetParticipantId()).isEqualTo(MATE);
            assertThat(request.getValue().evaluation()).isEqualTo(MannerEvaluation.LIKE);
            assertThat(response).isEqualTo(new TeammateEvaluationResponse(key, MannerEvaluation.LIKE, nextEvaluableAt));
        }

        @Test
        @DisplayName("이 모임 참가자 중 맞는 키가 없으면 404, 매너 평가 서비스를 부르지 않는다")
        void unknownKey() {
            givenCrew(null);
            givenParticipants();
            String canceledKey = codec.encode(CREW_ID, CANCELED);   // 참가 취소한 사람
            String otherCrewKey = codec.encode(999L, MATE);         // 다른 모임의 키

            assertThatThrownBy(() -> service.evaluate(CREW_ID, ME, canceledKey, MannerEvaluation.LIKE))
                    .isInstanceOf(NotFoundException.class).hasMessage("TARGET_PARTICIPANT_NOT_FOUND");
            assertThatThrownBy(() -> service.evaluate(CREW_ID, ME, otherCrewKey, MannerEvaluation.LIKE))
                    .isInstanceOf(NotFoundException.class);
            verify(mannerscoreVoteService, never()).evaluate(anyLong(), anyLong(), any());
        }

        @Test
        @DisplayName("참가자가 아니면 403, 매너 평가 서비스를 부르지 않는다")
        void notParticipant() {
            givenCrew(null);
            givenParticipants();

            assertThatThrownBy(() -> service.evaluate(CREW_ID, 999L, codec.encode(CREW_ID, MATE), MannerEvaluation.LIKE))
                    .isInstanceOf(ForbiddenException.class);
            verify(mannerscoreVoteService, never()).evaluate(anyLong(), anyLong(), any());
        }

        @Test
        @DisplayName("매너 평가 서비스의 409(2주 안 재평가)는 data 까지 그대로 전달된다")
        void conflictPassThrough() {
            givenCrew(null);
            givenParticipants();
            ConflictException conflict = new ConflictException("2주 안에 이미 평가한 상대입니다.", "cooldown-data");
            given(mannerscoreVoteService.evaluate(eq(ME), eq(CREW_ID), any())).willThrow(conflict);

            assertThatThrownBy(() -> service.evaluate(CREW_ID, ME, codec.encode(CREW_ID, MATE), MannerEvaluation.DISLIKE))
                    .isSameAs(conflict);
        }

        @Test
        @DisplayName("내 키로 평가하면 매너 평가 서비스가 자기 평가를 막도록 그대로 넘긴다")
        void selfKeyPassedThrough() {
            givenCrew(null);
            givenParticipants();
            given(mannerscoreVoteService.evaluate(eq(ME), eq(CREW_ID), any()))
                    .willReturn(new MannerEvaluationResponse(CREW_ID, ME, LocalDateTime.of(2026, 11, 15, 9, 0)));

            service.evaluate(CREW_ID, ME, codec.encode(CREW_ID, ME), MannerEvaluation.LIKE);

            ArgumentCaptor<MannerEvaluationRequest> request = ArgumentCaptor.forClass(MannerEvaluationRequest.class);
            verify(mannerscoreVoteService).evaluate(eq(ME), eq(CREW_ID), request.capture());
            assertThat(request.getValue().targetParticipantId()).isEqualTo(ME);
        }
    }

    @Nested
    @DisplayName("동료 차단·해제")
    class Block {

        private final Member me = Member.builder().id(ME).build();
        private final Member mate = Member.builder().id(MATE).build();
        private final String mateKey = codec.encode(CREW_ID, MATE);

        private void givenTeammates() {
            givenCrew(null);
            givenParticipants();
        }

        @Test
        @DisplayName("차단하면 요청자를 잠근 뒤 확인하고, 이 모임과 함께 저장한다. 응답에는 키만 돌려준다")
        void block() {
            givenTeammates();
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(me));
            given(memberRepository.getReferenceById(MATE)).willReturn(mate);
            given(crewRepository.getReferenceById(CREW_ID)).willReturn(crew);

            TeammateBlockResponse response = service.block(CREW_ID, ME, mateKey);

            assertThat(response).isEqualTo(new TeammateBlockResponse(mateKey, true));
            ArgumentCaptor<MemberBlock> saved = ArgumentCaptor.forClass(MemberBlock.class);
            InOrder order = inOrder(memberRepository, teammateBlockRepository);
            order.verify(memberRepository).findByIdForUpdate(ME);
            order.verify(teammateBlockRepository).findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(ME, MATE);
            order.verify(teammateBlockRepository).saveAndFlush(saved.capture());
            assertThat(saved.getValue().getBlocker()).isSameAs(me);
            assertThat(saved.getValue().getBlocked()).isSameAs(mate);
            assertThat(saved.getValue().getCrew()).isSameAs(crew);
        }

        @Test
        @DisplayName("이미 차단 중이면 409 ALREADY_BLOCKED, 저장하지 않는다")
        void alreadyBlocked() {
            givenTeammates();
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(me));
            given(teammateBlockRepository.findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(ME, MATE))
                    .willReturn(Optional.of(MemberBlock.builder().blocker(me).blocked(mate).build()));

            assertThatThrownBy(() -> service.block(CREW_ID, ME, mateKey))
                    .isInstanceOf(ConflictException.class).hasMessage(RunningTeammateService.ALREADY_BLOCKED);
            verify(teammateBlockRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("저장 중 유일 제약 위반(동시에 먼저 들어간 차단)도 409 ALREADY_BLOCKED")
        void uniqueViolation() {
            givenTeammates();
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(me));
            given(teammateBlockRepository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("uk_member_block_pair"));

            assertThatThrownBy(() -> service.block(CREW_ID, ME, mateKey))
                    .isInstanceOf(ConflictException.class).hasMessage(RunningTeammateService.ALREADY_BLOCKED);
        }

        @Test
        @DisplayName("내 키로 차단하면 400 SELF_BLOCK, 잠그지도 저장하지도 않는다")
        void self() {
            givenTeammates();

            assertThatThrownBy(() -> service.block(CREW_ID, ME, codec.encode(CREW_ID, ME)))
                    .isInstanceOf(BadRequestException.class).hasMessage(RunningTeammateService.SELF_BLOCK);
            verify(memberRepository, never()).findByIdForUpdate(any());
            verify(teammateBlockRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("요청자가 참가자가 아니면 403 (차단·해제 모두)")
        void notParticipant() {
            givenTeammates();

            assertThatThrownBy(() -> service.block(CREW_ID, CANCELED, mateKey)).isInstanceOf(ForbiddenException.class);
            assertThatThrownBy(() -> service.unblock(CREW_ID, 999L, mateKey)).isInstanceOf(ForbiddenException.class);
            verify(teammateBlockRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("맞는 키가 없으면 404 TARGET_PARTICIPANT_NOT_FOUND (참가 취소한 사람·다른 모임 키)")
        void unknownKey() {
            givenTeammates();

            assertThatThrownBy(() -> service.block(CREW_ID, ME, codec.encode(CREW_ID, CANCELED)))
                    .isInstanceOf(NotFoundException.class).hasMessage("TARGET_PARTICIPANT_NOT_FOUND");
            assertThatThrownBy(() -> service.unblock(CREW_ID, ME, codec.encode(999L, MATE)))
                    .isInstanceOf(NotFoundException.class).hasMessage("TARGET_PARTICIPANT_NOT_FOUND");
        }

        @Test
        @DisplayName("해제하면 요청자를 잠근 뒤 차단 중인 행을 soft delete 한다")
        void unblock() {
            givenTeammates();
            MemberBlock active = MemberBlock.builder().blocker(me).blocked(mate).crew(crew).build();
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(me));
            given(teammateBlockRepository.findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(ME, MATE))
                    .willReturn(Optional.of(active));

            service.unblock(CREW_ID, ME, mateKey);

            assertThat(active.getDeletedAt()).isNotNull();
            InOrder order = inOrder(memberRepository, teammateBlockRepository);
            order.verify(memberRepository).findByIdForUpdate(ME);
            order.verify(teammateBlockRepository).findFirstByBlocker_IdAndBlocked_IdAndDeletedAtIsNull(ME, MATE);
        }

        @Test
        @DisplayName("차단 중이 아니면 해제는 404 BLOCK_NOT_FOUND")
        void unblockNotBlocked() {
            givenTeammates();
            given(memberRepository.findByIdForUpdate(ME)).willReturn(Optional.of(me));

            assertThatThrownBy(() -> service.unblock(CREW_ID, ME, mateKey))
                    .isInstanceOf(NotFoundException.class).hasMessage(RunningTeammateService.BLOCK_NOT_FOUND);
        }
    }
}
