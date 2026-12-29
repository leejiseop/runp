package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.NotFoundException;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.FindLoginIdCodeRequest;
import com.runb.api.modules.auth.dto.FindLoginIdResponse;
import com.runb.api.modules.auth.dto.PasswordResetCodeRequest;
import com.runb.api.modules.auth.dto.PasswordResetRequest;
import com.runb.api.modules.auth.dto.PasswordResetTokenResponse;
import com.runb.api.modules.auth.repository.PasswordResetTokenRepository;
import com.runb.api.modules.auth.type.EmailCodePurpose;
import com.runb.api.modules.member.entity.Member;
import com.runb.api.modules.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/**
 * 아이디 찾기 · 비밀번호 찾기 (로그인 전). 본인 확인은 가입한 이메일로 받은 인증번호로 한다 (EmailCodeService).
 *
 * 아이디 찾기:   이메일 → 인증번호 받기 → 인증번호 확인 → 아이디
 * 비밀번호 찾기: 아이디 + 이메일 → 인증번호 받기 → 인증번호 확인 → 재설정 토큰 → 새 비밀번호 저장
 *
 * 인증번호를 받는 단계는 가입된 이메일인지와 상관없이 항상 같은 응답을 준다 (가입 여부를 알려주지 않는다).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AccountRecoveryService {

    static final Duration RESET_TOKEN_TTL = Duration.ofMinutes(10);

    private static final String RESET_EXPIRED_MESSAGE = "비밀번호 재설정 시간이 지났습니다. 처음부터 다시 진행해 주세요.";

    private final MemberRepository memberRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailCodeService emailCodeService;
    private final PasswordEncoder passwordEncoder;
    private final AuthService authService;

    /** 아이디 찾기 1단계: 이 이메일로 가입한 회원이 있으면 인증번호를 메일로 보낸다. */
    public EmailCodeSentResponse sendFindLoginIdCode(FindLoginIdCodeRequest request) {
        String email = normalizeEmail(request.email());
        Long memberId = memberRepository.findByEmailAndDeletedAtIsNull(email)
                .map(Member::getId)
                .orElse(null);
        return emailCodeService.send(EmailCodePurpose.FIND_LOGIN_ID, email, memberId);
    }

    /** 아이디 찾기 2단계: 인증번호가 맞으면 아이디를 알려준다. */
    public FindLoginIdResponse findLoginId(EmailCodeVerifyRequest request) {
        Long memberId = emailCodeService.verify(EmailCodePurpose.FIND_LOGIN_ID, normalizeEmail(request.email()), request.code());
        // 인증번호를 받은 뒤 그 사이에 탈퇴한 경우
        Member member = memberRepository.findByIdAndDeletedAtIsNull(memberId)
                .orElseThrow(() -> new NotFoundException("회원을 찾을 수 없습니다."));
        return new FindLoginIdResponse(member.getLoginId());
    }

    /** 비밀번호 찾기 1단계: 아이디와 이메일이 같은 회원의 것이면 인증번호를 메일로 보낸다. */
    public EmailCodeSentResponse sendPasswordResetCode(PasswordResetCodeRequest request) {
        String email = normalizeEmail(request.email());
        Long memberId = memberRepository.findByLoginIdAndDeletedAtIsNull(request.loginId())
                .filter(member -> member.getEmail().equals(email))
                .map(Member::getId)
                .orElse(null);
        return emailCodeService.send(EmailCodePurpose.RESET_PASSWORD, email, memberId);
    }

    /**
     * 비밀번호 찾기 2단계: 인증번호가 맞으면 재설정 토큰을 발급한다 (10분, 한 번만 쓸 수 있다).
     * 인증번호를 확인하는 단계와 새 비밀번호를 저장하는 단계를 나눠서, 인증번호가 틀렸을 때 새 비밀번호를 다시 입력하지 않게 한다.
     */
    public PasswordResetTokenResponse verifyPasswordResetCode(EmailCodeVerifyRequest request) {
        Long memberId = emailCodeService.verify(EmailCodePurpose.RESET_PASSWORD, normalizeEmail(request.email()), request.code());
        String resetToken = UUID.randomUUID().toString(); // SecureRandom 으로 만든 122비트 난수
        passwordResetTokenRepository.save(resetToken, memberId, RESET_TOKEN_TTL);
        return PasswordResetTokenResponse.of(resetToken, RESET_TOKEN_TTL);
    }

    /**
     * 비밀번호 찾기 3단계: 재설정 토큰을 확인하고 새 비밀번호로 바꾼다 (트랜잭션이 끝날 때 UPDATE 된다).
     * 비밀번호를 잊었거나 다른 사람이 알고 있을 수 있으므로 로그인한 기기를 모두 로그아웃시킨다 (refresh token 삭제).
     */
    @Transactional
    public void resetPassword(PasswordResetRequest request) {
        Member member = passwordResetTokenRepository.consume(request.resetToken())
                .flatMap(memberRepository::findByIdAndDeletedAtIsNull)
                .orElseThrow(() -> new BadRequestException(RESET_EXPIRED_MESSAGE));

        member.changePassword(passwordEncoder.encode(request.newPassword()));
        authService.logout(member.getId());
    }

    // 회원가입과 같은 기준으로 저장된 이메일과 비교한다 (MemberService.signup)
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
