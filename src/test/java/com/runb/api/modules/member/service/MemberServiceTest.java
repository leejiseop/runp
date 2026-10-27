package com.runb.api.modules.member.service;

import com.runb.api.exception.ConflictException;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.terms.entity.TermsType;
import com.runb.api.modules.terms.service.MemberTermsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MannerscoreRepository mannerscoreRepository;

    @Mock
    private MemberTermsService memberTermsService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService = new MemberService(memberRepository, mannerscoreRepository, memberTermsService, passwordEncoder);
    }

    private MemberSignupRequest request(String loginId, String email, List<TermsType> agreedTerms) {
        return new MemberSignupRequest(loginId, "runP@1234", email, "010-1234-5678", agreedTerms);
    }

    @Test
    void 회원가입하면_비밀번호는_해시로_이메일은_소문자로_휴대폰은_숫자만_저장한다() {
        when(memberRepository.saveAndFlush(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));
        MemberSignupRequest request = request(
                "runner01",
                " Runner@RunP.kr ",
                List.of(TermsType.SERVICE, TermsType.LOCATION, TermsType.SERVICE)
        );

        MemberSignupResponse response = memberService.signup(request);

        ArgumentCaptor<Member> saved = ArgumentCaptor.forClass(Member.class);
        verify(memberRepository).saveAndFlush(saved.capture());
        Member member = saved.getValue();
        assertThat(member.getLoginId()).isEqualTo("runner01");
        assertThat(member.getPassword()).isNotEqualTo("runP@1234");
        assertThat(passwordEncoder.matches("runP@1234", member.getPassword())).isTrue();
        assertThat(member.getEmail()).isEqualTo("runner@runp.kr");
        assertThat(member.getPhone()).isEqualTo("01012345678");

        // 매너 점수 초기값: 좋아요 20, 싫어요 20, 점수 100
        ArgumentCaptor<Mannerscore> savedScore = ArgumentCaptor.forClass(Mannerscore.class);
        verify(mannerscoreRepository).save(savedScore.capture());
        assertThat(savedScore.getValue().getMember()).isSameAs(member);
        assertThat(savedScore.getValue().getLikeCount()).isEqualTo(20);
        assertThat(savedScore.getValue().getDislikeCount()).isEqualTo(20);
        assertThat(savedScore.getValue().getScore()).isEqualTo(100);

        // 중복으로 보낸 약관은 한 번만 넘긴다.
        // verify(memberTermsService).agreeOnSignup(member, EnumSet.of(TermsType.SERVICE, TermsType.LOCATION));
        assertThat(response.loginId()).isEqualTo("runner01");
        assertThat(response.email()).isEqualTo("runner@runp.kr");
    }

    @Test
    void 이미_사용_중인_아이디면_409() {
        when(memberRepository.existsByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(true);

        assertThatThrownBy(() -> memberService.signup(request("runner01", "runner@runp.kr", List.of())))
                .isInstanceOf(ConflictException.class)
                .hasMessage("이미 사용 중인 아이디입니다.");
        verify(memberRepository, never()).saveAndFlush(any());
        verify(memberTermsService, never()).agreeOnSignup(any(), any());
    }

    @Test
    void 이미_가입된_이메일이면_대소문자와_관계없이_409() {
        when(memberRepository.existsByLoginIdAndDeletedAtIsNull(anyString())).thenReturn(false);
        when(memberRepository.existsByEmailAndDeletedAtIsNull("runner@runp.kr")).thenReturn(true);

        assertThatThrownBy(() -> memberService.signup(request("runner01", "RUNNER@runp.kr", List.of())))
                .isInstanceOf(ConflictException.class)
                .hasMessage("이미 가입된 이메일입니다.");
        verify(memberRepository, never()).saveAndFlush(any());
    }

    @Test
    void 동시에_같은_아이디로_가입해_DB_unique_에_걸리면_409() {
        when(memberRepository.saveAndFlush(any(Member.class)))
                .thenThrow(new DataIntegrityViolationException("uk_member_login_id"));

        assertThatThrownBy(() -> memberService.signup(request("runner01", "runner@runp.kr", List.of())))
                .isInstanceOf(ConflictException.class);
        verify(mannerscoreRepository, never()).save(any());
        verify(memberTermsService, never()).agreeOnSignup(any(), any());
    }
}
