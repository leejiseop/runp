package com.runb.api.modules.member.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.oauth.OAuthProvider;
import com.runb.api.modules.auth.service.AuthService;
import com.runb.api.modules.auth.service.SignupEmailService;
import com.runb.api.modules.crew.service.CrewParticipantService;
import com.runb.api.modules.mannerscore.entity.Mannerscore;
import com.runb.api.modules.mannerscore.repository.MannerscoreRepository;
import com.runb.api.modules.member.dto.MemberSignupRequest;
import com.runb.api.modules.member.dto.MemberSignupResponse;
import com.runb.api.modules.member.dto.MemberWithdrawRequest;
import com.runb.api.modules.member.dto.PasswordChangeRequest;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.entity.MemberSocialAccount;
import com.runb.api.modules.member.repository.MemberRepository;
import com.runb.api.modules.member.repository.MemberSocialAccountRepository;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private MemberSocialAccountRepository memberSocialAccountRepository;

    @Mock
    private MannerscoreRepository mannerscoreRepository;

    @Mock
    private MemberTermsService memberTermsService;

    @Mock
    private AuthService authService;

    @Mock
    private SignupEmailService signupEmailService;

    @Mock
    private CrewParticipantService crewParticipantService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private MemberService memberService;

    @BeforeEach
    void setUp() {
        memberService = new MemberService(memberRepository, memberSocialAccountRepository, mannerscoreRepository,
                memberTermsService, passwordEncoder, authService, signupEmailService, crewParticipantService);
    }

    private MemberSignupRequest request(String loginId, String email, List<TermsType> agreedTerms) {
        return new MemberSignupRequest(loginId, "runP@1234", email, "verified-token", "010-1234-5678", agreedTerms);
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
        verify(memberTermsService).agreeOnSignup(member, EnumSet.of(TermsType.SERVICE, TermsType.LOCATION));
        assertThat(response.loginId()).isEqualTo("runner01");
        assertThat(response.email()).isEqualTo("runner@runp.kr");

        // 소문자로 바꾼 이메일로 인증을 확인하고, 가입이 끝나면 인증 토큰을 다시 쓰지 못하게 지운다
        verify(signupEmailService).checkVerified("runner@runp.kr", "verified-token");
        verify(signupEmailService).markUsed("verified-token");
    }

    @Test
    void 이메일_인증을_하지_않았으면_400_이고_저장하지_않는다() {
        doThrow(new BadRequestException("이메일 인증이 만료되었습니다. 이메일 인증을 다시 해 주세요."))
                .when(signupEmailService).checkVerified("runner@runp.kr", "verified-token");

        assertThatThrownBy(() -> memberService.signup(request("runner01", "runner@runp.kr", List.of())))
                .isInstanceOf(BadRequestException.class);
        verify(memberRepository, never()).saveAndFlush(any());
        verify(signupEmailService, never()).markUsed(any());
    }

    @Test
    void 아이디가_중복이면_이메일_인증_토큰을_지우지_않아_고쳐서_다시_보낼_수_있다() {
        when(memberRepository.existsByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(true);

        assertThatThrownBy(() -> memberService.signup(request("runner01", "runner@runp.kr", List.of())))
                .isInstanceOf(ConflictException.class);
        verify(signupEmailService, never()).markUsed(any());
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
    void 게스트로_가입하면_난수_아이디와_정해진_비밀번호_이메일_휴대폰으로_저장하고_약관을_모두_동의한다() {
        when(memberRepository.saveAndFlush(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Member first = memberService.guestSignup();
        Member second = memberService.guestSignup();

        assertThat(first.getLoginId()).matches("guest_[0-9a-f]{12}");
        assertThat(first.getLoginId()).isNotEqualTo(second.getLoginId());
        assertThat(first.getEmail()).isEqualTo(first.getLoginId() + "@runp.com");
        assertThat(first.getPhone()).isEqualTo("01012341234");
        assertThat(first.getPassword()).isNotEqualTo("pass1234!");
        assertThat(passwordEncoder.matches("pass1234!", first.getPassword())).isTrue();

        verify(mannerscoreRepository, times(2)).save(any(Mannerscore.class));
        verify(memberTermsService).agreeAllOnSignup(first);
        verify(memberTermsService).agreeAllOnSignup(second);
        verify(signupEmailService, never()).checkVerified(any(), any());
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

    private Member savedMember() {
        return Member.builder()
                .id(1L)
                .loginId("runner01")
                .password(passwordEncoder.encode("runP@1234"))
                .email("runner@runp.kr")
                .phone("01012345678")
                .build();
    }

    @Test
    void 비밀번호를_바꾸면_새_비밀번호의_해시로_바뀐다() {
        Member member = savedMember();
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        memberService.changePassword(1L, new PasswordChangeRequest("runP@1234", "newPass@123"));

        assertThat(passwordEncoder.matches("newPass@123", member.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("runP@1234", member.getPassword())).isFalse();
    }

    @Test
    void 현재_비밀번호가_틀리면_400_이고_바뀌지_않는다() {
        Member member = savedMember();
        String before = member.getPassword();
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> memberService.changePassword(1L, new PasswordChangeRequest("wrong@1234", "newPass@123")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("현재 비밀번호가 올바르지 않습니다.");
        assertThat(member.getPassword()).isEqualTo(before);
    }

    @Test
    void 새_비밀번호가_현재와_같으면_400() {
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(savedMember()));

        assertThatThrownBy(() -> memberService.changePassword(1L, new PasswordChangeRequest("runP@1234", "runP@1234")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("현재 비밀번호와 다른 비밀번호를 입력해 주세요.");
    }

    @Test
    void 탈퇴했거나_없는_회원이면_404() {
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.changePassword(1L, new PasswordChangeRequest("runP@1234", "newPass@123")))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void 탈퇴하면_개인정보를_마스킹하고_soft_delete_하고_로그인을_끊는다() {
        Member member = savedMember();
        String oldPasswordHash = member.getPassword();
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        memberService.withdraw(1L, new MemberWithdrawRequest("runP@1234"));

        assertThat(member.getLoginId()).isEqualTo("withdrawn_1");
        assertThat(member.getEmail()).isEqualTo("withdrawn_1@withdrawn.invalid");
        assertThat(member.getPhone()).isEmpty();
        // 예전 비밀번호 해시도 남기지 않고, 예전 비밀번호로는 맞지 않는다
        assertThat(member.getPassword()).isNotEqualTo(oldPasswordHash);
        assertThat(passwordEncoder.matches("runP@1234", member.getPassword())).isFalse();
        assertThat(member.getDeletedAt()).isNotNull();
        verify(authService).logout(1L);
        verify(crewParticipantService).leaveAllOnWithdraw(1L);
    }

    @Test
    void 탈퇴할_때_비밀번호가_틀리면_400_이고_아무것도_바뀌지_않는다() {
        Member member = savedMember();
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> memberService.withdraw(1L, new MemberWithdrawRequest("wrong@1234")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("비밀번호가 올바르지 않습니다.");
        assertThat(member.getLoginId()).isEqualTo("runner01");
        assertThat(member.getDeletedAt()).isNull();
        verify(authService, never()).logout(any());
        verify(crewParticipantService, never()).leaveAllOnWithdraw(any());
    }

    @Test
    void 비밀번호가_있는_회원이_비밀번호_없이_탈퇴하면_400() {
        Member member = savedMember();
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> memberService.withdraw(1L, new MemberWithdrawRequest(null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("비밀번호를 입력해 주세요.");
        assertThat(member.getDeletedAt()).isNull();
    }

    private Member socialMember() {
        return Member.builder()
                .id(2L)
                .loginId("google_3f9a0c1b7e2d")
                .email("runner@gmail.com")
                .build();
    }

    @Test
    void 소셜_가입_회원은_비밀번호_없이_탈퇴하고_소셜_연동도_지운다() {
        Member member = socialMember();
        MemberSocialAccount account = MemberSocialAccount.builder()
                .id(10L).member(member).provider(OAuthProvider.GOOGLE).providerId("google-sub-123").build();
        when(memberRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(member));
        when(memberSocialAccountRepository.findAllByMemberIdAndDeletedAtIsNull(2L)).thenReturn(List.of(account));

        memberService.withdraw(2L, new MemberWithdrawRequest(null));

        assertThat(member.getDeletedAt()).isNotNull();
        assertThat(member.getEmail()).isEqualTo("withdrawn_2@withdrawn.invalid");
        // 구글 sub 도 개인정보라 남기지 않는다
        assertThat(account.getDeletedAt()).isNotNull();
        assertThat(account.getProviderId()).isEqualTo("withdrawn_10");
        verify(authService).logout(2L);
    }

    @Test
    void 소셜_가입_회원이_비밀번호를_바꾸려_하면_400() {
        when(memberRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(socialMember()));

        assertThatThrownBy(() -> memberService.changePassword(2L, new PasswordChangeRequest("runP@1234", "newPass@123")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 소셜_가입은_비밀번호와_휴대폰_없이_자동_아이디로_저장하고_매너_점수와_약관을_저장한다() {
        when(memberRepository.saveAndFlush(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Member member = memberService.socialSignup(OAuthProvider.GOOGLE, "runner@gmail.com",
                List.of(TermsType.SERVICE, TermsType.SERVICE));

        assertThat(member.getLoginId()).matches("google_[0-9a-f]{12}");
        assertThat(member.getEmail()).isEqualTo("runner@gmail.com");
        assertThat(member.getPassword()).isNull();
        assertThat(member.getPhone()).isNull();
        verify(mannerscoreRepository).save(any(Mannerscore.class));
        verify(memberTermsService).agreeOnSignup(member, EnumSet.of(TermsType.SERVICE));
    }

    @Test
    void 이미_탈퇴했거나_없는_회원이_탈퇴하면_404() {
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.withdraw(1L, new MemberWithdrawRequest("runP@1234")))
                .isInstanceOf(NotFoundException.class);
        verify(authService, never()).logout(any());
    }
}
