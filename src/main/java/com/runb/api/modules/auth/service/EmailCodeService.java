package com.runb.api.modules.auth.service;

import com.runb.api.exception.BadRequestException;
import com.runb.api.exception.TooManyRequestsException;
import com.runb.api.global.mail.EmailSender;
import com.runb.api.modules.auth.dto.EmailCodeSentResponse;
import com.runb.api.modules.auth.repository.EmailCode;
import com.runb.api.modules.auth.repository.EmailCodeRepository;
import com.runb.api.modules.auth.type.EmailCodePurpose;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;

/**
 * 이메일 인증번호 (아이디 찾기 · 비밀번호 찾기 본인 확인, 회원가입 이메일 인증)
 * 6자리 숫자를 메일로 보내고, 화면에 입력한 값과 비교한다. 인증번호는 Redis 에만 저장한다 (EmailCodeRepository).
 *
 * 마구 넣어 보기·메일 폭탄을 막는 규칙
 * - 인증번호는 5분 동안만 쓸 수 있고, 5번 틀리면 그 인증번호는 버린다 (다시 받아야 한다)
 * - 같은 이메일·같은 용도로는 1분에 한 번, 이메일 하나에 하루 10번까지만 보낸다
 */
@Service
@RequiredArgsConstructor
public class EmailCodeService {

    static final Duration CODE_TTL = Duration.ofMinutes(5);
    static final Duration RESEND_COOLDOWN = Duration.ofMinutes(1);
    static final int DAILY_SEND_LIMIT = 10;
    static final int MAX_FAILED_ATTEMPTS = 5;

    private static final int CODE_BOUND = 1_000_000; // 000000 ~ 999999

    private static final String COOLDOWN_MESSAGE =
            "인증번호는 " + RESEND_COOLDOWN.toMinutes() + "분에 한 번만 받을 수 있습니다. 잠시 후 다시 시도해 주세요.";
    private static final String DAILY_LIMIT_MESSAGE = "오늘 받을 수 있는 인증번호 횟수를 넘었습니다. 내일 다시 시도해 주세요.";
    private static final String CODE_EXPIRED_MESSAGE = "인증번호가 만료되었습니다. 인증번호를 다시 받아 주세요.";
    private static final String CODE_MISMATCH_MESSAGE = "인증번호가 올바르지 않습니다.";
    private static final String TOO_MANY_FAILURES_MESSAGE =
            "인증번호를 " + MAX_FAILED_ATTEMPTS + "번 틀렸습니다. 인증번호를 다시 받아 주세요.";

    private final EmailCodeRepository emailCodeRepository;
    private final EmailSender emailSender;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    /**
     * 인증번호를 만들어 저장하고, 찾을 회원이 있으면 메일로 보낸다.
     * 회원이 없어도 똑같이 인증번호를 저장하고 같은 응답을 준다 (메일만 보내지 않는다).
     * → 응답 내용·응답 시간(메일은 비동기)·인증번호 확인 결과 어디로도 가입 여부를 알아낼 수 없다.
     *
     * @param email    소문자로 바꾼 이메일
     * @param memberId 인증번호를 맞히면 찾아 줄 회원. 없으면 null
     */
    public EmailCodeSentResponse send(EmailCodePurpose purpose, String email, Long memberId) {
        return issue(purpose, email, memberId, memberId != null);
    }

    /**
     * 회원가입 이메일 인증: 아직 가입하지 않은 이메일로 인증번호를 보낸다 (찾을 회원이 없으므로 항상 메일을 보낸다).
     * 이미 가입된 이메일인지는 부르는 쪽(SignupEmailService)에서 먼저 확인한다.
     * @param email 소문자로 바꾼 이메일
     */
    public EmailCodeSentResponse sendForSignup(String email) {
        return issue(EmailCodePurpose.SIGNUP, email, null, true);
    }

    /**
     * 인증번호를 확인한다. 맞으면 인증번호를 지우고(한 번만 쓸 수 있다) 회원 id 를 돌려준다.
     * 틀리면 400. 5번째로 틀리면 인증번호를 지워서 더는 맞혀 볼 수 없게 한다.
     * 401 이 아니라 400 인 이유: 401 이면 프론트(authInterceptor)가 토큰 만료로 보고 재발급을 시도한다.
     *
     * @param email 소문자로 바꾼 이메일
     */
    public Long verify(EmailCodePurpose purpose, String email, String code) {
        EmailCode saved = consume(purpose, email, code);
        // 회원이 없는 이메일의 인증번호는 메일로 나간 적이 없으므로, 우연히 맞혀도 틀린 것과 똑같이 응답한다.
        if (saved.memberId() == null) {
            throw new BadRequestException(CODE_MISMATCH_MESSAGE);
        }
        return saved.memberId();
    }

    /**
     * 회원가입 이메일 인증번호를 확인한다. 규칙(5분, 5번 틀리면 다시 받기, 한 번만 쓰기)은 verify 와 같다.
     * 맞으면 아무것도 돌려주지 않는다 — 이 이메일의 주인임이 확인된 것이다.
     * @param email 소문자로 바꾼 이메일
     */
    public void verifyForSignup(String email, String code) {
        consume(EmailCodePurpose.SIGNUP, email, code);
    }

    private EmailCodeSentResponse issue(EmailCodePurpose purpose, String email, Long memberId, boolean sendMail) {
        if (!emailCodeRepository.startCooldown(purpose, email, RESEND_COOLDOWN)) {
            throw new TooManyRequestsException(COOLDOWN_MESSAGE);
        }
        if (emailCodeRepository.increaseDailyCount(email, LocalDate.now(clock)) > DAILY_SEND_LIMIT) {
            throw new TooManyRequestsException(DAILY_LIMIT_MESSAGE);
        }

        String code = String.format("%06d", random.nextInt(CODE_BOUND));
        emailCodeRepository.save(purpose, email, new EmailCode(memberId, code), CODE_TTL);
        if (sendMail) {
            emailSender.send(email, subject(purpose), body(purpose, code));
        }
        return new EmailCodeSentResponse(CODE_TTL.toSeconds(), RESEND_COOLDOWN.toSeconds());
    }

    // 인증번호가 맞으면 지우고(한 번만 쓸 수 있다) 저장해 둔 값을 돌려준다.
    private EmailCode consume(EmailCodePurpose purpose, String email, String code) {
        EmailCode saved = emailCodeRepository.find(purpose, email)
                .orElseThrow(() -> new BadRequestException(CODE_EXPIRED_MESSAGE));

        if (!matches(saved.code(), code)) {
            if (emailCodeRepository.increaseFailedCount(purpose, email, CODE_TTL) >= MAX_FAILED_ATTEMPTS) {
                emailCodeRepository.delete(purpose, email);
                throw new BadRequestException(TOO_MANY_FAILURES_MESSAGE);
            }
            throw new BadRequestException(CODE_MISMATCH_MESSAGE);
        }

        // 같은 인증번호로 동시에 두 번 요청해도 한 번만 통과시킨다 (먼저 지운 쪽만 true).
        if (!emailCodeRepository.delete(purpose, email)) {
            throw new BadRequestException(CODE_MISMATCH_MESSAGE);
        }
        return saved;
    }

    // 걸리는 시간으로 몇 번째 자리까지 맞았는지 알 수 없게, 길이가 같으면 항상 끝까지 비교한다.
    private boolean matches(String saved, String input) {
        return MessageDigest.isEqual(saved.getBytes(StandardCharsets.UTF_8), input.getBytes(StandardCharsets.UTF_8));
    }

    private String subject(EmailCodePurpose purpose) {
        return "[런팟] " + purpose.getTitle() + " 인증번호";
    }

    private String body(EmailCodePurpose purpose, String code) {
        return """
                런팟 %s 인증번호입니다.

                인증번호: %s

                %d분 안에 화면에 입력해 주세요.
                본인이 요청하지 않았다면 이 메일은 무시해 주세요. 인증번호는 다른 사람에게 알려주지 마세요.
                """.formatted(purpose.getTitle(), code, CODE_TTL.toMinutes());
    }
}
