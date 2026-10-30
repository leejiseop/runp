package com.runb.api.global.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DiscordWebhookAppenderTest {

    private final LoggerContext context = new LoggerContext();
    private final Logger logger = context.getLogger("com.runb.api.exception.GlobalExceptionHandler");

    private FakeAppender appender;

    @BeforeEach
    void setUp() {
        // 실제 앱에서는 Logback 이 넣어 주는 MDC 저장소. 직접 만든 LoggerContext 에는 없어서 넣어 준다
        context.setMDCAdapter(new LogbackMDCAdapter());
        appender = new FakeAppender();
        appender.setContext(context);
        appender.setName("TEST");
        appender.setWebhookUrl("https://discord.test/api/webhooks/1/token");
        appender.setEnv("prod");
        appender.setDedupeWindowSeconds(60);
        appender.setMaxPerMinute(3);
        appender.start();
    }

    @Test
    @DisplayName("로그 한 건을 embed 하나로 보내고, 스택트레이스와 줄바꿈·따옴표를 JSON 으로 이스케이프한다")
    void sendsEmbed() {
        appender.doAppend(event(Level.ERROR, "Unhandled \"exception\"", new IllegalStateException("boom")));

        assertThat(appender.payloads).hasSize(1);
        String payload = appender.payloads.getFirst();
        assertThat(payload).contains("\"title\":\"🚨 ERROR · prod\"");
        assertThat(payload).contains("Unhandled \\\"exception\\\"");
        assertThat(payload).contains("IllegalStateException: boom");
        assertThat(payload).contains("{\"name\":\"위치\",\"value\":\"`GlobalExceptionHandler`\",\"inline\":true}");
        assertThat(payload).contains("{\"name\":\"예외\",\"value\":\"`IllegalStateException`\",\"inline\":true}");
        assertThat(payload).contains("\"allowed_mentions\":{\"parse\":[]}");
        assertThat(payload).contains("\"color\":" + 0xE74C3C);
        assertThat(payload).doesNotContain("\n");
    }

    @Test
    @DisplayName("스택트레이스는 우리 코드 줄만 남기고 나머지는 생략한 줄 수로 보여주며, 원인(Caused by)도 붙인다")
    void compactsStackTrace() {
        Exception exception = new RuntimeException("wrap", new java.sql.SQLException("db down"));

        appender.doAppend(event(Level.ERROR, "Unhandled exception", exception));

        String payload = appender.payloads.getFirst();
        assertThat(payload).contains("RuntimeException: wrap\\n  at DiscordWebhookAppenderTest.compactsStackTrace(DiscordWebhookAppenderTest.java:");
        assertThat(payload).contains("줄 생략");
        assertThat(payload).contains("Caused by: SQLException: db down");
        assertThat(payload).doesNotContain("org.junit");
        assertThat(payload).doesNotContain("java.lang.RuntimeException");
    }

    @Test
    @DisplayName("메시지의 예외 클래스 이름은 짧게 줄이고, 마크다운 글자는 이스케이프한다")
    void shortensAndEscapesMessage() {
        appender.doAppend(event(Level.WARN, "com.runb.api.exception.NotFoundException: COURSE_NOT_FOUND", null));

        String payload = appender.payloads.getFirst();
        assertThat(payload).contains("\"title\":\"⚠️ WARN · prod\"");
        assertThat(payload).contains("**NotFoundException: COURSE\\\\_NOT\\\\_FOUND**");
        assertThat(payload).doesNotContain("com.runb.api.exception.NotFoundException");
        assertThat(payload).doesNotContain("\"name\":\"예외\"");
    }

    @Test
    @DisplayName("요청 정보(MDC)가 있으면 요청 칸에 메서드·경로를 보여준다")
    void showsRequest() {
        LoggingEvent event = event(Level.WARN, "Required parameter not found.", null);
        event.setMDCPropertyMap(Map.of(RequestLogContextFilter.REQUEST_KEY, "GET /api/reviews"));

        appender.doAppend(event);

        assertThat(appender.payloads.getFirst())
                .contains("{\"name\":\"요청\",\"value\":\"`GET /api/reviews`\",\"inline\":false}");
    }

    @Test
    @DisplayName("숫자만 다른 같은 로그는 묶어서 한 번만 보내고, 창이 지나면 생략한 건수를 붙여 다시 보낸다")
    void dedupesSimilarLogs() {
        appender.doAppend(event(Level.WARN, "Course not found: 1", null));
        appender.doAppend(event(Level.WARN, "Course not found: 2", null));
        appender.doAppend(event(Level.WARN, "Course not found: 3", null));
        assertThat(appender.payloads).hasSize(1);

        appender.time += 60_000;
        appender.doAppend(event(Level.WARN, "Course not found: 4", null));

        assertThat(appender.payloads).hasSize(2);
        assertThat(appender.payloads.get(1)).contains("같은 로그 2건 생략");
    }

    @Test
    @DisplayName("분당 전송 한도를 넘긴 로그는 버리고, 다음 전송에 누락 건수를 붙인다")
    void limitsPerMinute() {
        for (int i = 0; i < 5; i++) {
            appender.doAppend(event(Level.ERROR, "different error " + (char) ('a' + i), null));
        }
        assertThat(appender.payloads).hasSize(3);

        appender.time += 60_000;
        appender.doAppend(event(Level.ERROR, "another error", null));

        assertThat(appender.payloads).hasSize(4);
        assertThat(appender.payloads.get(3)).contains("직전 2건 누락");
    }

    @Test
    @DisplayName("웹훅 URL 이 비어 있으면 아무것도 보내지 않는다")
    void disabledWithoutUrl() {
        FakeAppender disabled = new FakeAppender();
        disabled.setContext(context);
        disabled.setWebhookUrl("");
        disabled.start();

        disabled.doAppend(event(Level.ERROR, "error", null));

        assertThat(disabled.isStarted()).isTrue();
        assertThat(disabled.payloads).isEmpty();
    }

    private LoggingEvent event(Level level, String message, Throwable throwable) {
        LoggingEvent event = new LoggingEvent(Logger.class.getName(), logger, level, message, throwable, null);
        event.setTimeStamp(appender.time);
        return event;
    }

    private static class FakeAppender extends DiscordWebhookAppender {
        private final List<String> payloads = new ArrayList<>();
        private long time = 1_700_000_000_000L;

        @Override
        protected int post(String payload) {
            payloads.add(payload);
            return 204;
        }

        @Override
        protected long now() {
            return time;
        }
    }
}
