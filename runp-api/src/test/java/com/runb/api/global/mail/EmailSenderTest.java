package com.runb.api.global.mail;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

// @Async 는 스프링 프록시가 있어야 동작해서, 여기서는 send 가 바로(동기로) 실행된다.
@ExtendWith(OutputCaptureExtension.class)
class EmailSenderTest {

    private static final String TO = "runner@runp.kr";
    private static final String BODY = "인증번호: 123456";

    // application.yml 과 같은 설정(mail.smtp.auth=true)에 계정만 비운 상태 — IDE 실행 설정에 MAIL_* 를 안 넣었을 때
    private JavaMailSenderImpl mailSenderWithoutAccount() {
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost("127.0.0.1");
        mailSender.setPort(1); // 계정이 없으면 서버에 연결하기 전에 실패한다
        mailSender.setUsername("");
        mailSender.setPassword("");
        Properties properties = new Properties();
        properties.put("mail.smtp.auth", "true");
        mailSender.setJavaMailProperties(properties);
        return mailSender;
    }

    @Test
    void 계정이_비어_있으면_기동할_때_경고를_남긴다(CapturedOutput output) {
        new EmailSender(mailSenderWithoutAccount(), "", "");

        assertThat(output).contains("MAIL_USERNAME 이 비어 있어 인증번호 메일을 보낼 수 없습니다");
    }

    @Test
    void 계정이_있으면_기동할_때_경고하지_않는다(CapturedOutput output) {
        new EmailSender(mailSenderWithoutAccount(), "", "runp.sender@gmail.com");

        assertThat(output).doesNotContain("MAIL_USERNAME 이 비어 있어");
    }

    @Test
    void SMTP_로그인에_실패하면_원인을_남기고_받는_사람_주소와_인증번호는_남기지_않는다(CapturedOutput output) {
        EmailSender emailSender = new EmailSender(mailSenderWithoutAccount(), "", "");

        emailSender.send(TO, "[런팟] 아이디 찾기 인증번호", BODY);

        assertThat(output)
                .contains("메일 서버 로그인에 실패했습니다")
                .contains("no password specified")
                .doesNotContain(TO)
                .doesNotContain("123456");
    }
}
