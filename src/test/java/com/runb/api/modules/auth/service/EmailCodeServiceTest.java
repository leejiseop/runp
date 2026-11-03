package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.global.mail.EmailSender;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.repository.EmailCode;
import com.runb.api.modules.auth.repository.EmailCodeRepository;
import com.runb.api.modules.auth.type.EmailCodePurpose;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailCodeServiceTest {

    private static final String EMAIL = "runner@runp.kr";
    private static final EmailCodePurpose PURPOSE = EmailCodePurpose.FIND_LOGIN_ID;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-30T03:00:00Z"), SEOUL);

    @Mock
    private EmailCodeRepository emailCodeRepository;

    @Mock
    private EmailSender emailSender;

    private EmailCodeService emailCodeService;

    @BeforeEach
    void setUp() {
        emailCodeService = new EmailCodeService(emailCodeRepository, emailSender, CLOCK);
    }

    private void allowSend() {
        when(emailCodeRepository.startCooldown(PURPOSE, EMAIL, EmailCodeService.RESEND_COOLDOWN)).thenReturn(true);
        when(emailCodeRepository.increaseDailyCount(EMAIL, LocalDate.of(2026, 10, 30))).thenReturn(1L);
    }

    // ---- 인증번호 보내기 ----

    @Test
    void 회원이_있으면_6자리_인증번호를_저장하고_메일로_보낸다() {
        allowSend();

        EmailCodeSentResponse response = emailCodeService.send(PURPOSE, EMAIL, 1L);

        assertThat(response.expiresIn()).isEqualTo(300);
        assertThat(response.resendAvailableIn()).isEqualTo(60);

        ArgumentCaptor<EmailCode> saved = ArgumentCaptor.forClass(EmailCode.class);
        verify(emailCodeRepository).save(eq(PURPOSE), eq(EMAIL), saved.capture(), eq(Duration.ofMinutes(5)));
        assertThat(saved.getValue().memberId()).isEqualTo(1L);
        assertThat(saved.getValue().code()).matches("\\d{6}");

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq(EMAIL), eq("[런팟] 아이디 찾기 인증번호"), body.capture());
        assertThat(body.getValue()).contains(saved.getValue().code());
    }

    @Test
    void 회원이_없어도_인증번호를_저장하고_같은_응답을_주지만_메일은_보내지_않는다() {
        allowSend();

        EmailCodeSentResponse response = emailCodeService.send(PURPOSE, EMAIL, null);

        assertThat(response).isEqualTo(new EmailCodeSentResponse(300, 60));
        ArgumentCaptor<EmailCode> saved = ArgumentCaptor.forClass(EmailCode.class);
        verify(emailCodeRepository).save(eq(PURPOSE), eq(EMAIL), saved.capture(), any());
        assertThat(saved.getValue().memberId()).isNull();
        verify(emailSender, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void 일분_안에_다시_받으면_429_이고_이전_인증번호를_그대로_둔다() {
        when(emailCodeRepository.startCooldown(PURPOSE, EMAIL, EmailCodeService.RESEND_COOLDOWN)).thenReturn(false);

        assertThatThrownBy(() -> emailCodeService.send(PURPOSE, EMAIL, 1L))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessage("인증번호는 1분에 한 번만 받을 수 있습니다. 잠시 후 다시 시도해 주세요.");
        verify(emailCodeRepository, never()).save(any(), anyString(), any(), any());
        verify(emailSender, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void 이메일_하나에_하루_10번을_넘게_받으면_429() {
        when(emailCodeRepository.startCooldown(PURPOSE, EMAIL, EmailCodeService.RESEND_COOLDOWN)).thenReturn(true);
        when(emailCodeRepository.increaseDailyCount(EMAIL, LocalDate.of(2026, 10, 30))).thenReturn(11L);

        assertThatThrownBy(() -> emailCodeService.send(PURPOSE, EMAIL, 1L))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessage("오늘 받을 수 있는 인증번호 횟수를 넘었습니다. 내일 다시 시도해 주세요.");
        verify(emailSender, never()).send(anyString(), anyString(), anyString());
    }

    // ---- 인증번호 확인 ----

    @Test
    void 인증번호가_맞으면_인증번호를_지우고_회원_id_를_돌려준다() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.of(new EmailCode(1L, "123456")));
        when(emailCodeRepository.delete(PURPOSE, EMAIL)).thenReturn(true);

        assertThat(emailCodeService.verify(PURPOSE, EMAIL, "123456")).isEqualTo(1L);
        verify(emailCodeRepository).delete(PURPOSE, EMAIL);
    }

    @Test
    void 인증번호가_없거나_만료됐으면_400() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> emailCodeService.verify(PURPOSE, EMAIL, "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("인증번호가 만료되었습니다. 인증번호를 다시 받아 주세요.");
    }

    @Test
    void 인증번호가_틀리면_400_이고_틀린_횟수만_올린다() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.of(new EmailCode(1L, "123456")));
        when(emailCodeRepository.increaseFailedCount(PURPOSE, EMAIL, EmailCodeService.CODE_TTL)).thenReturn(1L);

        assertThatThrownBy(() -> emailCodeService.verify(PURPOSE, EMAIL, "654321"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("인증번호가 올바르지 않습니다.");
        verify(emailCodeRepository, never()).delete(PURPOSE, EMAIL);
    }

    @Test
    void 다섯_번째로_틀리면_인증번호를_지워서_더_맞혀_볼_수_없게_한다() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.of(new EmailCode(1L, "123456")));
        when(emailCodeRepository.increaseFailedCount(PURPOSE, EMAIL, EmailCodeService.CODE_TTL)).thenReturn(5L);

        assertThatThrownBy(() -> emailCodeService.verify(PURPOSE, EMAIL, "654321"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("인증번호를 5번 틀렸습니다. 인증번호를 다시 받아 주세요.");
        verify(emailCodeRepository).delete(PURPOSE, EMAIL);
    }

    @Test
    void 회원이_없는_이메일의_인증번호는_맞혀도_틀린_것과_같은_400() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.of(new EmailCode(null, "123456")));
        when(emailCodeRepository.delete(PURPOSE, EMAIL)).thenReturn(true);

        assertThatThrownBy(() -> emailCodeService.verify(PURPOSE, EMAIL, "123456"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("인증번호가 올바르지 않습니다.");
    }

    // ---- 회원가입 이메일 인증 ----

    @Test
    void 회원가입_인증번호는_찾을_회원이_없어도_메일로_보낸다() {
        when(emailCodeRepository.startCooldown(EmailCodePurpose.SIGNUP, EMAIL, EmailCodeService.RESEND_COOLDOWN)).thenReturn(true);
        when(emailCodeRepository.increaseDailyCount(EMAIL, LocalDate.of(2026, 10, 30))).thenReturn(1L);

        EmailCodeSentResponse response = emailCodeService.sendForSignup(EMAIL);

        assertThat(response).isEqualTo(new EmailCodeSentResponse(300, 60));
        ArgumentCaptor<EmailCode> saved = ArgumentCaptor.forClass(EmailCode.class);
        verify(emailCodeRepository).save(eq(EmailCodePurpose.SIGNUP), eq(EMAIL), saved.capture(), eq(Duration.ofMinutes(5)));
        assertThat(saved.getValue().memberId()).isNull();
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender).send(eq(EMAIL), eq("[런팟] 회원가입 인증번호"), body.capture());
        assertThat(body.getValue()).contains(saved.getValue().code());
    }

    @Test
    void 회원가입_인증번호가_맞으면_회원이_없어도_통과하고_인증번호를_지운다() {
        when(emailCodeRepository.find(EmailCodePurpose.SIGNUP, EMAIL)).thenReturn(Optional.of(new EmailCode(null, "123456")));
        when(emailCodeRepository.delete(EmailCodePurpose.SIGNUP, EMAIL)).thenReturn(true);

        emailCodeService.verifyForSignup(EMAIL, "123456");

        verify(emailCodeRepository).delete(EmailCodePurpose.SIGNUP, EMAIL);
    }

    @Test
    void 회원가입_인증번호도_틀리면_400_이고_틀린_횟수를_올린다() {
        when(emailCodeRepository.find(EmailCodePurpose.SIGNUP, EMAIL)).thenReturn(Optional.of(new EmailCode(null, "123456")));
        when(emailCodeRepository.increaseFailedCount(EmailCodePurpose.SIGNUP, EMAIL, EmailCodeService.CODE_TTL)).thenReturn(1L);

        assertThatThrownBy(() -> emailCodeService.verifyForSignup(EMAIL, "654321"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("인증번호가 올바르지 않습니다.");
        verify(emailCodeRepository, never()).delete(EmailCodePurpose.SIGNUP, EMAIL);
    }

    @Test
    void 같은_인증번호를_다른_요청이_먼저_썼으면_400() {
        when(emailCodeRepository.find(PURPOSE, EMAIL)).thenReturn(Optional.of(new EmailCode(1L, "123456")));
        when(emailCodeRepository.delete(PURPOSE, EMAIL)).thenReturn(false);

        assertThatThrownBy(() -> emailCodeService.verify(PURPOSE, EMAIL, "123456"))
                .isInstanceOf(BadRequestException.class);
    }
}
