package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.ForbiddenException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.dto.CrewCommentSliceResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.crew.entity.CrewParticipant;
import com.runb.api.modules.crew.entity.CrewParticipantId;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.lang.reflect.RecordComponent;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CrewCommentServiceTest {

    private static final Long CREW_ID = 1L;
    private static final Long MEMBER_A_ID = 1L;
    private static final Long MEMBER_B_ID = 2L;
    private static final Long MEMBER_C_ID = 3L;

    @Mock
    private CrewCommentRepository crewCommentRepository;
    @Mock
    private CrewRepository crewRepository;
    @Mock
    private CrewParticipantRepository crewParticipantRepository;
    @Mock
    private MemberRepository memberRepository;

    @InjectMocks
    private CrewCommentService crewCommentService;

    private Crew crew;
    private Member memberA;
    private Member memberB;
    private Member memberC;

    @BeforeEach
    void setUp() {
        crew = Crew.builder().id(CREW_ID).build();
        memberA = Member.builder().id(MEMBER_A_ID).build();
        memberB = Member.builder().id(MEMBER_B_ID).build();
        memberC = Member.builder().id(MEMBER_C_ID).build();
    }

    private CrewParticipant participant(Member member, String nickname, OffsetDateTime canceledAt) {
        return participant(member, nickname, canceledAt, false);
    }

    private CrewParticipant participant(Member member, String nickname, OffsetDateTime canceledAt, boolean isHost) {
        return CrewParticipant.builder()
                .crew(crew)
                .member(member)
                .isHost(isHost)
                .randomNickname(nickname)
                .joinedAt(OffsetDateTime.now())
                .canceledAt(canceledAt)
                .build();
    }

    private CrewComment comment(Long id, Member author, String content) {
        return CrewComment.builder().id(id).crew(crew).member(author).content(content).build();
    }

    @Test
    @DisplayName("댓글 목록에 작성자 닉네임·방장 여부와 내 댓글 여부가 들어간다 (나간 참가자는 닉네임 그대로)")
    void getComments_withNicknameAndMine() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(eq(CREW_ID), eq(0L), any(Pageable.class)))
                .willReturn(List.of(
                        comment(10L, memberA, "6시 55분에 모여요"),
                        comment(11L, memberB, "저는 조금 늦어요"),
                        comment(12L, memberA, "천천히 오세요")));
        given(crewParticipantRepository.findById_CrewIdAndId_MemberIdIn(CREW_ID, Set.of(MEMBER_A_ID, MEMBER_B_ID)))
                .willReturn(List.of(
                        participant(memberA, "달리는 치타", null, true), // A 가 방장
                        participant(memberB, "쉬어가는 표범", OffsetDateTime.now())));

        CrewCommentSliceResponse response = crewCommentService.getComments(CREW_ID, MEMBER_A_ID, null, null);

        assertThat(response.comments())
                .extracting(CrewCommentResponse::authorNickname, CrewCommentResponse::isHost, CrewCommentResponse::mine)
                .containsExactly(
                        tuple("달리는 치타", true, true),
                        tuple("쉬어가는 표범", false, false),
                        tuple("달리는 치타", true, true));
        // 댓글 수와 상관없이 닉네임 조회는 한 번
        verify(crewParticipantRepository, times(1)).findById_CrewIdAndId_MemberIdIn(anyLong(), anyCollection());
    }

    @Test
    @DisplayName("참가자 행이 없는 작성자는 '알 수 없는 러너'로 보여준다")
    void getComments_unknownAuthor() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(eq(CREW_ID), eq(0L), any(Pageable.class)))
                .willReturn(List.of(comment(10L, memberC, "안녕하세요")));
        given(crewParticipantRepository.findById_CrewIdAndId_MemberIdIn(CREW_ID, Set.of(MEMBER_C_ID)))
                .willReturn(List.of());

        CrewCommentSliceResponse response = crewCommentService.getComments(CREW_ID, MEMBER_A_ID, null, null);

        assertThat(response.comments().getFirst().authorNickname()).isEqualTo(CrewCommentService.UNKNOWN_NICKNAME);
        assertThat(response.comments().getFirst().isHost()).isFalse();
        assertThat(response.comments().getFirst().mine()).isFalse();
    }

    @Test
    @DisplayName("댓글이 없으면 닉네임을 조회하지 않는다")
    void getComments_empty() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByCrew_IdAndIdGreaterThanAndDeletedAtIsNullOrderByIdAsc(eq(CREW_ID), eq(0L), any(Pageable.class)))
                .willReturn(List.of());

        CrewCommentSliceResponse response = crewCommentService.getComments(CREW_ID, MEMBER_A_ID, null, null);

        assertThat(response.comments()).isEmpty();
        verify(crewParticipantRepository, never()).findById_CrewIdAndId_MemberIdIn(anyLong(), anyCollection());
    }

    @Test
    @DisplayName("참가자는 댓글을 작성할 수 있고, 응답에 내 닉네임·mine·작성 일시(+09:00)가 들어간다")
    void createComment_success() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_A_ID)))
                .willReturn(Optional.of(participant(memberA, "달리는 치타", null)));
        given(memberRepository.findById(MEMBER_A_ID)).willReturn(Optional.of(memberA));
        // 저장할 때 Auditing 이 작성 일시를 채우는 것처럼 UTC 시각을 넣는다
        given(crewCommentRepository.save(any(CrewComment.class))).willAnswer(invocation -> {
            CrewComment saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "createdAt", OffsetDateTime.of(2026, 10, 30, 12, 10, 0, 0, ZoneOffset.UTC));
            return saved;
        });

        CrewCommentResponse response = crewCommentService.createComment(CREW_ID, MEMBER_A_ID, "6시 55분에 모여요");

        assertThat(response.content()).isEqualTo("6시 55분에 모여요");
        assertThat(response.authorNickname()).isEqualTo("달리는 치타");
        assertThat(response.isHost()).isFalse();
        assertThat(response.mine()).isTrue();
        assertThat(response.createdAt()).isEqualTo(OffsetDateTime.of(2026, 10, 30, 21, 10, 0, 0, ZoneOffset.ofHours(9)));
        verify(crewCommentRepository).save(any(CrewComment.class));
    }

    @Test
    @DisplayName("댓글 응답에는 작성자 회원 id(memberId)가 없다")
    void commentResponse_hasNoMemberId() {
        assertThat(CrewCommentResponse.class.getRecordComponents())
                .extracting(RecordComponent::getName)
                .doesNotContain("memberId")
                .contains("isHost");
    }

    @Test
    @DisplayName("방장이 댓글을 작성하면 응답의 isHost 가 true")
    void createComment_byHost() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_A_ID)))
                .willReturn(Optional.of(participant(memberA, "달리는 치타", null, true)));
        given(memberRepository.findById(MEMBER_A_ID)).willReturn(Optional.of(memberA));
        given(crewCommentRepository.save(any(CrewComment.class))).willAnswer(invocation -> invocation.getArgument(0));

        CrewCommentResponse response = crewCommentService.createComment(CREW_ID, MEMBER_A_ID, "제가 방장이에요");

        assertThat(response.isHost()).isTrue();
    }

    @Test
    @DisplayName("비참가자가 댓글을 작성하면 403")
    void createComment_notParticipant() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_B_ID)))
                .willReturn(Optional.empty());

        assertThatThrownBy(() -> crewCommentService.createComment(CREW_ID, MEMBER_B_ID, "안녕하세요"))
                .isInstanceOf(ForbiddenException.class);
        verify(crewCommentRepository, never()).save(any());
    }

    @Test
    @DisplayName("참가를 취소한 사람이 댓글을 작성하면 403")
    void createComment_canceledParticipant() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_B_ID)))
                .willReturn(Optional.of(participant(memberB, "쉬어가는 표범", OffsetDateTime.now())));

        assertThatThrownBy(() -> crewCommentService.createComment(CREW_ID, MEMBER_B_ID, "안녕하세요"))
                .isInstanceOf(ForbiddenException.class);
        verify(crewCommentRepository, never()).save(any());
    }

    @Test
    @DisplayName("내 댓글을 수정하면 응답에 내 닉네임과 mine 이 들어간다")
    void updateComment_success() {
        CrewComment myComment = comment(10L, memberA, "원래 내용");
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_A_ID)))
                .willReturn(Optional.of(participant(memberA, "달리는 치타", null)));
        given(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(10L, CREW_ID)).willReturn(Optional.of(myComment));

        CrewCommentResponse response = crewCommentService.updateComment(CREW_ID, 10L, MEMBER_A_ID, "바꾼 내용");

        assertThat(response.content()).isEqualTo("바꾼 내용");
        assertThat(response.authorNickname()).isEqualTo("달리는 치타");
        assertThat(response.mine()).isTrue();
    }

    @Test
    @DisplayName("남의 댓글을 수정하면 403")
    void updateComment_notAuthor() {
        CrewComment commentByB = comment(10L, memberB, "원래 내용");
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_A_ID)))
                .willReturn(Optional.of(participant(memberA, "달리는 치타", null)));
        given(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(10L, CREW_ID)).willReturn(Optional.of(commentByB));

        assertThatThrownBy(() -> crewCommentService.updateComment(CREW_ID, 10L, MEMBER_A_ID, "바꾼 내용"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(commentByB.getContent()).isEqualTo("원래 내용");
    }

    @Test
    @DisplayName("댓글을 삭제하면 행을 지우지 않고 삭제 시각만 기록한다 (soft delete)")
    void deleteComment_softDelete() {
        CrewComment myComment = comment(10L, memberA, "지울 댓글");
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(10L, CREW_ID)).willReturn(Optional.of(myComment));

        crewCommentService.deleteComment(CREW_ID, 10L, MEMBER_A_ID);

        assertThat(myComment.getDeletedAt()).isNotNull();
        verify(crewCommentRepository, never()).delete(any());
        verify(crewCommentRepository, never()).deleteById(any());
    }

    @Test
    @DisplayName("이미 삭제한 댓글을 수정하면 404")
    void updateComment_deleted() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.findById(new CrewParticipantId(CREW_ID, MEMBER_A_ID)))
                .willReturn(Optional.of(participant(memberA, "달리는 치타", null)));
        // 삭제된 댓글은 DeletedAtIsNull 조회에 걸리지 않는다
        given(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(10L, CREW_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewCommentService.updateComment(CREW_ID, 10L, MEMBER_A_ID, "바꾼 내용"))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("댓글을 찾을 수 없습니다.");
    }

    @Test
    @DisplayName("이미 삭제한 댓글을 다시 삭제하면 404")
    void deleteComment_deleted() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByIdAndCrew_IdAndDeletedAtIsNull(10L, CREW_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> crewCommentService.deleteComment(CREW_ID, 10L, MEMBER_A_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("댓글을 찾을 수 없습니다.");
    }
}
