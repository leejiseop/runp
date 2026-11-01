package com.runb.api.global.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 메일 발송 (SMTP, application.yml 의 spring.mail.*)
 *
 * 비동기로 보낸다 (@Async) — SMTP 는 1~3초 걸려서 API 응답을 기다리게 하지 않으려는 것과,
 * "가입된 이메일일 때만 메일을 보내는" 곳에서 응답 시간 차이로 가입 여부를 알아내지 못하게 하려는 것이다.
 * 그래서 발송에 실패해도 호출한 쪽은 모른다. 실패는 ERROR 로그로 남긴다 (dev/prod 는 Discord 알림).
 */
@Slf4j
@Component
public class EmailSender {

    private final JavaMailSender mailSender;
    private final String from;

    public EmailSender(
            JavaMailSender mailSender,
            @Value("${mail.from:}") String from,
            @Value("${spring.mail.username:}") String username
    ) {
        this.mailSender = mailSender;
        this.from = from;
        if (!StringUtils.hasText(username)) {
            // 계정 없이 떠도 앱은 동작하고 메일만 못 보낸다. 기동할 때 바로 알 수 있게 한 번 남긴다.
            log.warn("MAIL_USERNAME 이 비어 있어 인증번호 메일을 보낼 수 없습니다. MAIL_USERNAME, MAIL_PASSWORD 환경변수를 넣어 주세요.");
        }
    }

    @Async
    public void send(String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (StringUtils.hasText(from)) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        try {
            mailSender.send(message);
        } catch (MailAuthenticationException e) {
            // SMTP 로그인 실패: 계정이 비었거나("no password specified") 앱 비밀번호가 틀림("535 ... BadCredentials").
            // 서버 응답에는 주소·본문이 들어 있지 않아서 원인을 알 수 있게 같이 남긴다.
            log.error("메일 서버 로그인에 실패했습니다. MAIL_USERNAME, MAIL_PASSWORD 를 확인해 주세요. subject={}, reason={}",
                    subject, e.getMostSpecificCause().getMessage());
        } catch (MailException e) {
            // 받는 사람 주소·본문(인증번호)이 로그에 남지 않도록 예외 종류만 남긴다.
            log.error("메일을 보내지 못했습니다. subject={}, error={}", subject, e.getClass().getSimpleName());
        }
    }
}
