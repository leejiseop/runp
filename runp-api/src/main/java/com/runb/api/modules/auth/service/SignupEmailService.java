package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.ConflictException;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.dto.EmailCodeVerifyRequest;
import com.runb.api.modules.auth.dto.SignupEmailCodeRequest;
import com.runb.api.modules.auth.dto.SignupEmailVerifiedResponse;
import com.runb.api.modules.auth.repository.SignupEmailTokenRepository;
import com.runb.api.modules.member.repository.MemberRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/**
 * 회원가입 이메일 인증 (아이디 가입 전). 이메일 주인임을 확인해야 가입할 수 있다.
 * 이메일 → 인증번호 받기 → 인증번호 확인 → 이메일 인증 토큰 → 회원가입 요청에 같이 보낸다 (MemberService.signup)
 *
 * 왜 필요한가: 소셜 로그인은 같은 이메일로 가입한 회원에 자동으로 연동된다 (OAuthAccountService).
 * 이메일 주인을 확인하지 않고 가입받으면, 남의 이메일로 먼저 가입해 둔 계정에 그 이메일 주인의 구글 계정이 연동될 수 있다.
 *
 * 개발·시연 중에는 signup.email-verification-enabled=false 로 꺼 둘 수 있다 (가입 때 확인만 건너뛴다). 운영 전에는 켠다.
 */
@Service
@Transactional(readOnly = true)
public class SignupEmailService {

    // 인증을 마친 뒤 나머지 가입 정보(아이디·비밀번호·휴대폰·약관)를 입력할 시간
    static final Duration VERIFIED_TOKEN_TTL = Duration.ofMinutes(30);

    private static final String NOT_VERIFIED_MESSAGE = "이메일 인증이 만료되었습니다. 이메일 인증을 다시 해 주세요.";

    private final MemberRepository memberRepository;
    private final EmailCodeService emailCodeService;
    private final SignupEmailTokenRepository signupEmailTokenRepository;

    // false 면 회원가입 때 이메일 인증을 확인하지 않는다 (개발·시연용). application.yml 의 signup.email-verification-enabled
    private final boolean verificationEnabled;

    public SignupEmailService(
            MemberRepository memberRepository,
            EmailCodeService emailCodeService,
            SignupEmailTokenRepository signupEmailTokenRepository,
            @Value("${signup.email-verification-enabled}") boolean verificationEnabled
    ) {
        this.memberRepository = memberRepository;
        this.emailCodeService = emailCodeService;
        this.signupEmailTokenRepository = signupEmailTokenRepository;
        this.verificationEnabled = verificationEnabled;
    }

    /**
     * 1단계: 인증번호를 메일로 보낸다.
     * 회원가입 화면은 원래 "이미 가입된 이메일입니다"(409)를 알려 주므로, 가입된 이메일이면 메일을 보내지 않고 바로 409 를 준다.
     */
    public EmailCodeSentResponse sendCode(SignupEmailCodeRequest request) {
        String email = normalizeEmail(request.email());
        if (memberRepository.existsByEmailAndDeletedAtIsNull(email)) {
            throw new ConflictException("이미 가입된 이메일입니다.");
        }
        return emailCodeService.sendForSignup(email);
    }

    /** 2단계: 인증번호가 맞으면 이메일 인증 토큰을 발급한다 (30분). */
    public SignupEmailVerifiedResponse verifyCode(EmailCodeVerifyRequest request) {
        String email = normalizeEmail(request.email());
        emailCodeService.verifyForSignup(email, request.code());

        String token = UUID.randomUUID().toString(); // SecureRandom 으로 만든 122비트 난수
        signupEmailTokenRepository.save(token, email, VERIFIED_TOKEN_TTL);
        return SignupEmailVerifiedResponse.of(token, VERIFIED_TOKEN_TTL);
    }

    /**
     * 회원가입 때: 이 토큰이 이 이메일로 인증을 마친 것인지 확인한다. 아니면 400.
     * 이메일 인증을 꺼 두었으면(signup.email-verification-enabled=false) 확인하지 않는다.
     * 토큰은 여기서 지우지 않는다 — 아이디 중복 등으로 가입이 실패해도 인증을 다시 받지 않고 고쳐서 보낼 수 있게.
     * @param email 소문자로 바꾼 이메일
     */
    public void checkVerified(String email, String token) {
        if (!verificationEnabled) {
            return;
        }
        if (token == null || token.isBlank()) {
            throw new BadRequestException("이메일 인증을 해 주세요.");
        }
        boolean verified = signupEmailTokenRepository.findEmail(token)
                .map(email::equals)
                .orElse(false);
        if (!verified) {
            throw new BadRequestException(NOT_VERIFIED_MESSAGE);
        }
    }

    /** 가입이 끝나면 토큰을 지운다 (같은 토큰으로 다시 가입하지 못하게) */
    public void markUsed(String token) {
        if (token != null && !token.isBlank()) {
            signupEmailTokenRepository.delete(token);
        }
    }

    // 회원가입과 같은 기준으로 저장된 이메일과 비교한다 (MemberService.signup)
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
