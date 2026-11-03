package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.SignupEmailCodeRequest;
import com.runb.api.modules.auth.dto.SignupEmailVerifiedResponse;
import com.runb.api.modules.auth.repository.SignupEmailTokenRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SignupEmailServiceTest {

    private static final String EMAIL = "runner@runp.kr";

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private EmailCodeService emailCodeService;

    @Mock
    private SignupEmailTokenRepository signupEmailTokenRepository;

    private SignupEmailService signupEmailService;

    @BeforeEach
    void setUp() {
        signupEmailService = new SignupEmailService(memberRepository, emailCodeService, signupEmailTokenRepository, true);
    }

    // ---- 인증번호 받기 ----

    @Test
    void 가입하지_않은_이메일이면_소문자로_바꿔_인증번호를_보낸다() {
        when(memberRepository.existsByEmailAndDeletedAtIsNull(EMAIL)).thenReturn(false);
        when(emailCodeService.sendForSignup(EMAIL)).thenReturn(new EmailCodeSentResponse(300, 60));

        EmailCodeSentResponse response = signupEmailService.sendCode(new SignupEmailCodeRequest(" Runner@RunP.kr "));

        assertThat(response).isEqualTo(new EmailCodeSentResponse(300, 60));
    }

    @Test
    void 이미_가입된_이메일이면_409_이고_메일을_보내지_않는다() {
        when(memberRepository.existsByEmailAndDeletedAtIsNull(EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> signupEmailService.sendCode(new SignupEmailCodeRequest(EMAIL)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("이미 가입된 이메일입니다.");
        verify(emailCodeService, never()).sendForSignup(anyString());
    }

    // ---- 인증번호 확인 ----

    @Test
    void 인증번호가_맞으면_이메일을_담은_인증_토큰을_30분짜리로_발급한다() {
        SignupEmailVerifiedResponse response = signupEmailService.verifyCode(new EmailCodeVerifyRequest("Runner@runp.kr", "123456"));

        verify(emailCodeService).verifyForSignup(EMAIL, "123456");
        verify(signupEmailTokenRepository).save(response.emailVerificationToken(), EMAIL, Duration.ofMinutes(30));
        assertThat(response.expiresIn()).isEqualTo(1800);
    }

    @Test
    void 인증번호가_틀리면_토큰을_발급하지_않는다() {
        doThrow(new BadRequestException("인증번호가 올바르지 않습니다."))
                .when(emailCodeService).verifyForSignup(EMAIL, "654321");

        assertThatThrownBy(() -> signupEmailService.verifyCode(new EmailCodeVerifyRequest(EMAIL, "654321")))
                .isInstanceOf(BadRequestException.class);
        verify(signupEmailTokenRepository, never()).save(anyString(), anyString(), any());
    }

    // ---- 회원가입 때 확인 ----

    @Test
    void 같은_이메일로_인증한_토큰이면_통과한다() {
        when(signupEmailTokenRepository.findEmail("token")).thenReturn(Optional.of(EMAIL));

        assertThatCode(() -> signupEmailService.checkVerified(EMAIL, "token")).doesNotThrowAnyException();
    }

    @Test
    void 다른_이메일로_인증한_토큰이면_400() {
        when(signupEmailTokenRepository.findEmail("token")).thenReturn(Optional.of("other@runp.kr"));

        assertThatThrownBy(() -> signupEmailService.checkVerified(EMAIL, "token"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("이메일 인증이 만료되었습니다. 이메일 인증을 다시 해 주세요.");
    }

    @Test
    void 만료됐거나_이미_쓴_토큰이면_400() {
        when(signupEmailTokenRepository.findEmail("token")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> signupEmailService.checkVerified(EMAIL, "token"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void 이메일_인증_토큰_없이_가입하면_400() {
        assertThatThrownBy(() -> signupEmailService.checkVerified(EMAIL, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("이메일 인증을 해 주세요.");
        verify(signupEmailTokenRepository, never()).findEmail(any());
    }

    @Test
    void 이메일_인증을_꺼_두면_토큰_없이도_가입할_수_있다() {
        SignupEmailService disabled = new SignupEmailService(memberRepository, emailCodeService, signupEmailTokenRepository, false);

        assertThatCode(() -> disabled.checkVerified(EMAIL, null)).doesNotThrowAnyException();
        disabled.markUsed(null);
        verify(signupEmailTokenRepository, never()).findEmail(any());
        verify(signupEmailTokenRepository, never()).delete(any());
    }

    @Test
    void 가입이_끝나면_토큰을_지운다() {
        signupEmailService.markUsed("token");

        verify(signupEmailTokenRepository).delete("token");
    }
}
