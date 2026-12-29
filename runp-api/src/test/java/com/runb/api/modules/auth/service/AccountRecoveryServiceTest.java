package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.FindLoginIdCodeRequest;
import com.runb.api.modules.auth.dto.PasswordResetCodeRequest;
import com.runb.api.modules.auth.dto.PasswordResetRequest;
import com.runb.api.modules.auth.dto.PasswordResetTokenResponse;
import com.runb.api.modules.auth.repository.PasswordResetTokenRepository;
import com.runb.api.modules.auth.type.EmailCodePurpose;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountRecoveryServiceTest {

    private static final EmailCodeSentResponse SENT = new EmailCodeSentResponse(300, 60);

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private EmailCodeService emailCodeService;

    @Mock
    private AuthService authService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AccountRecoveryService accountRecoveryService;

    @BeforeEach
    void setUp() {
        accountRecoveryService = new AccountRecoveryService(
                memberRepository, passwordResetTokenRepository, emailCodeService, passwordEncoder, authService);
    }

    private Member member() {
        return Member.builder()
                .id(1L)
                .loginId("runner01")
                .password(passwordEncoder.encode("runP@1234"))
                .email("runner@runp.kr")
                .phone("01012345678")
                .build();
    }

    // ---- 아이디 찾기 ----

    @Test
    void 아이디_찾기_인증번호는_이메일을_소문자로_바꿔_가입한_회원을_찾아_보낸다() {
        when(memberRepository.findByEmailAndDeletedAtIsNull("runner@runp.kr")).thenReturn(Optional.of(member()));
        when(emailCodeService.send(EmailCodePurpose.FIND_LOGIN_ID, "runner@runp.kr", 1L)).thenReturn(SENT);

        assertThat(accountRecoveryService.sendFindLoginIdCode(new FindLoginIdCodeRequest("Runner@RunP.kr")))
                .isEqualTo(SENT);
    }

    @Test
    void 가입되지_않은_이메일이어도_같은_응답을_준다_메일은_EmailCodeService_가_보내지_않는다() {
        when(memberRepository.findByEmailAndDeletedAtIsNull("nobody@runp.kr")).thenReturn(Optional.empty());
        when(emailCodeService.send(EmailCodePurpose.FIND_LOGIN_ID, "nobody@runp.kr", null)).thenReturn(SENT);

        assertThat(accountRecoveryService.sendFindLoginIdCode(new FindLoginIdCodeRequest("nobody@runp.kr")))
                .isEqualTo(SENT);
    }

    @Test
    void 아이디_찾기_인증번호가_맞으면_아이디를_돌려준다() {
        when(emailCodeService.verify(EmailCodePurpose.FIND_LOGIN_ID, "runner@runp.kr", "123456")).thenReturn(1L);
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member()));

        assertThat(accountRecoveryService.findLoginId(new EmailCodeVerifyRequest("runner@runp.kr", "123456")).loginId())
                .isEqualTo("runner01");
    }

    // ---- 비밀번호 찾기 ----

    @Test
    void 비밀번호_찾기_인증번호는_아이디와_이메일이_같은_회원의_것일_때_그_회원으로_보낸다() {
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(Optional.of(member()));
        when(emailCodeService.send(EmailCodePurpose.RESET_PASSWORD, "runner@runp.kr", 1L)).thenReturn(SENT);

        assertThat(accountRecoveryService.sendPasswordResetCode(new PasswordResetCodeRequest("runner01", "RUNNER@runp.kr")))
                .isEqualTo(SENT);
    }

    @Test
    void 아이디와_이메일이_맞지_않으면_회원_없이_보낸다_같은_응답() {
        when(memberRepository.findByLoginIdAndDeletedAtIsNull("runner01")).thenReturn(Optional.of(member()));
        when(emailCodeService.send(EmailCodePurpose.RESET_PASSWORD, "other@runp.kr", null)).thenReturn(SENT);

        assertThat(accountRecoveryService.sendPasswordResetCode(new PasswordResetCodeRequest("runner01", "other@runp.kr")))
                .isEqualTo(SENT);
        verify(emailCodeService, never()).send(EmailCodePurpose.RESET_PASSWORD, "other@runp.kr", 1L);
    }

    @Test
    void 비밀번호_찾기_인증번호가_맞으면_10분짜리_재설정_토큰을_발급한다() {
        when(emailCodeService.verify(EmailCodePurpose.RESET_PASSWORD, "runner@runp.kr", "123456")).thenReturn(1L);

        PasswordResetTokenResponse response =
                accountRecoveryService.verifyPasswordResetCode(new EmailCodeVerifyRequest("runner@runp.kr", "123456"));

        assertThat(response.resetToken()).isNotBlank();
        assertThat(response.expiresIn()).isEqualTo(600);
        verify(passwordResetTokenRepository).save(response.resetToken(), 1L, Duration.ofMinutes(10));
    }

    @Test
    void 재설정_토큰이_맞으면_새_비밀번호로_바꾸고_모든_기기를_로그아웃시킨다() {
        Member member = member();
        when(passwordResetTokenRepository.consume("reset-token")).thenReturn(Optional.of(1L));
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(member));

        accountRecoveryService.resetPassword(new PasswordResetRequest("reset-token", "newRunP@5678"));

        assertThat(passwordEncoder.matches("newRunP@5678", member.getPassword())).isTrue();
        verify(authService).logout(1L);
    }

    @Test
    void 재설정_토큰이_없거나_이미_썼으면_400_이고_비밀번호를_바꾸지_않는다() {
        when(passwordResetTokenRepository.consume("used-token")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountRecoveryService.resetPassword(new PasswordResetRequest("used-token", "newRunP@5678")))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("비밀번호 재설정 시간이 지났습니다. 처음부터 다시 진행해 주세요.");
        verify(memberRepository, never()).findByIdAndDeletedAtIsNull(anyLong());
        verify(authService, never()).logout(anyLong());
    }

    @Test
    void 재설정_토큰을_받은_뒤_탈퇴했으면_400() {
        when(passwordResetTokenRepository.consume("reset-token")).thenReturn(Optional.of(1L));
        when(memberRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountRecoveryService.resetPassword(new PasswordResetRequest("reset-token", "newRunP@5678")))
                .isInstanceOf(BadRequestException.class);
        verify(authService, never()).logout(anyLong());
    }
}
