package com.runb.api.modules.crew.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ForbiddenException;
import com.runb.api.modules.crew.dto.CrewCommentResponse;
import com.runb.api.modules.crew.entity.Crew;
import com.runb.api.modules.crew.entity.CrewComment;
import com.runb.api.modules.crew.repository.CrewCommentRepository;
import com.runb.api.modules.crew.repository.CrewParticipantRepository;
import com.runb.api.modules.crew.repository.CrewRepository;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CrewCommentServiceTest {

    private static final Long CREW_ID = 1L;
    private static final Long MEMBER_A_ID = 1L;
    private static final Long MEMBER_B_ID = 2L;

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

    @BeforeEach
    void setUp() {
        crew = Crew.builder().id(CREW_ID).build();
        memberA = Member.builder().id(MEMBER_A_ID).build();
        memberB = Member.builder().id(MEMBER_B_ID).build();
    }

    @Test
    @DisplayName("참가자는 댓글을 작성할 수 있다")
    void createComment_success() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(memberRepository.findById(MEMBER_A_ID)).willReturn(Optional.of(memberA));
        given(crewCommentRepository.save(any(CrewComment.class))).willAnswer(invocation -> invocation.getArgument(0));

        CrewCommentResponse response = crewCommentService.createComment(CREW_ID, MEMBER_A_ID, "6시 55분에 모여요");

        assertThat(response.content()).isEqualTo("6시 55분에 모여요");
        assertThat(response.memberId()).isEqualTo(MEMBER_A_ID);
        verify(crewCommentRepository).save(any(CrewComment.class));
    }

    @Test
    @DisplayName("비참가자가 댓글을 작성하면 403")
    void createComment_notParticipant() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_B_ID))
                .willReturn(false);

        assertThatThrownBy(() -> crewCommentService.createComment(CREW_ID, MEMBER_B_ID, "안녕하세요"))
                .isInstanceOf(ForbiddenException.class);
        verify(crewCommentRepository, never()).save(any());
    }

    @Test
    @DisplayName("남의 댓글을 수정하면 403")
    void updateComment_notAuthor() {
        CrewComment commentByB = CrewComment.builder().crew(crew).member(memberB).content("원래 내용").build();
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);
        given(crewCommentRepository.findByIdAndCrew_Id(10L, CREW_ID)).willReturn(Optional.of(commentByB));

        assertThatThrownBy(() -> crewCommentService.updateComment(CREW_ID, 10L, MEMBER_A_ID, "바꾼 내용"))
                .isInstanceOf(ForbiddenException.class);
        assertThat(commentByB.getContent()).isEqualTo("원래 내용");
    }

    @Test
    @DisplayName("100자를 넘는 댓글은 400")
    void createComment_tooLong() {
        given(crewRepository.findById(CREW_ID)).willReturn(Optional.of(crew));
        given(crewParticipantRepository.existsById_CrewIdAndId_MemberIdAndCanceledAtIsNull(CREW_ID, MEMBER_A_ID))
                .willReturn(true);

        assertThatThrownBy(() -> crewCommentService.createComment(CREW_ID, MEMBER_A_ID, "a".repeat(101)))
                .isInstanceOf(BadRequestException.class);
        verify(crewCommentRepository, never()).save(any());
    }
}
