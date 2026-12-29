package com.runb.api.global.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.AppenderBase;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

// 로그 한 건을 Discord 웹훅 메시지(embed) 하나로 보낸다. logback-spring.xml 에서 채널(웹훅)별로 하나씩 만든다.
// Spring 빈이 아니라 Logback 이 직접 만들기 때문에 설정값은 logback-spring.xml 에서 setter 로 받는다.
// 같은 로그가 몰리면 웹훅 rate limit 에 걸리므로, 같은 내용은 dedupeWindowSeconds 동안 한 번만 보내고 분당 전송 수도 제한한다.
// 전송 실패를 log.* 로 남기면 다시 이 Appender 로 들어오므로 Logback 상태 메시지(addWarn)로만 남긴다.
// AppenderBase.doAppend 가 synchronized 라서 아래 상태 필드는 한 번에 한 스레드만 만진다.
public class DiscordWebhookAppender extends AppenderBase<ILoggingEvent> {

    // Discord embed 제한: title 256자, description 4096자, field 값 1024자, embed 전체 6000자
    private static final int TITLE_LIMIT = 250;
    private static final int DESCRIPTION_LIMIT = 3500;
    private static final int MESSAGE_LIMIT = 1000;
    private static final int FIELD_VALUE_LIMIT = 1000;

    // 스택트레이스는 우리 코드(com.runb) 줄만 추려서 보여준다. 우리 코드 줄이 없으면 맨 위 몇 줄만 보여준다
    private static final String APP_PACKAGE = "com.runb.";
    private static final int MAX_APP_FRAMES = 8;
    private static final int FALLBACK_FRAMES = 3;
    private static final int MAX_CAUSE_DEPTH = 4;

    // "com.runb.api.exception.NotFoundException" → "NotFoundException" (메시지 안의 예외 클래스 이름을 짧게)
    private static final Pattern QUALIFIED_EXCEPTION =
            Pattern.compile("\\b(?:[a-z][\\w$]*\\.)+([A-Z][\\w$]*(?:Exception|Error))\\b");
    private static final int DEDUPE_KEY_MESSAGE_LIMIT = 200;
    private static final int DEDUPE_MAP_CLEANUP_SIZE = 500;
    private static final long RATE_WINDOW_MILLIS = 60_000;
    private static final long DEFAULT_RETRY_AFTER_MILLIS = 5_000;
    private static final long MAX_RETRY_AFTER_MILLIS = 60_000;

    private static final int COLOR_ERROR = 0xE74C3C;
    private static final int COLOR_WARN = 0xF1C40F;
    private static final int COLOR_OTHER = 0x95A5A6;

    private String webhookUrl = "";
    private String env = "unknown";
    private int dedupeWindowSeconds = 60;
    private int maxPerMinute = 20;

    private URI webhookUri;
    private HttpClient httpClient;

    private final Map<String, Long> lastSentAt = new HashMap<>();
    private final Map<String, Integer> suppressedCounts = new HashMap<>();
    private final Deque<Long> sentTimes = new ArrayDeque<>();
    private int droppedCount;
    private long pausedUntil;

    @Override
    public void start() {
        if (isEnabled()) {
            try {
                webhookUri = URI.create(webhookUrl.trim());
            } catch (IllegalArgumentException e) {
                addError("Discord 웹훅 URL 형식이 잘못되었다", e);
                return;
            }
            httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
        } else {
            addInfo("Discord 웹훅 URL 이 비어 있어 [" + getName() + "] 전송을 끈다");
        }
        super.start();
    }

    @Override
    public void stop() {
        super.stop();
        if (httpClient != null) {
            httpClient.close();
            httpClient = null;
        }
    }

    @Override
    protected void append(ILoggingEvent event) {
        if (!isEnabled() || isOwnLog(event)) {
            return;
        }
        long now = now();
        if (now < pausedUntil) {
            droppedCount++;
            return;
        }

        String key = dedupeKey(event);
        Long last = lastSentAt.get(key);
        if (last != null && now - last < dedupeWindowSeconds * 1000L) {
            suppressedCounts.merge(key, 1, Integer::sum);
            return;
        }

        while (!sentTimes.isEmpty() && now - sentTimes.peekFirst() >= RATE_WINDOW_MILLIS) {
            sentTimes.pollFirst();
        }
        if (sentTimes.size() >= maxPerMinute) {
            droppedCount++;
            return;
        }
        sentTimes.addLast(now);

        String payload = toPayload(event, suppressedCounts.getOrDefault(key, 0), droppedCount);
        try {
            int status = post(payload);
            if (status >= 200 && status < 300) {
                lastSentAt.put(key, now);
                suppressedCounts.remove(key);
                droppedCount = 0;
            } else {
                droppedCount++;
                addWarn("Discord 웹훅 응답 " + status + " [" + getName() + "]");
            }
        } catch (IOException e) {
            droppedCount++;
            addWarn("Discord 웹훅 전송 실패 [" + getName() + "]", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            droppedCount++;
        }

        if (lastSentAt.size() > DEDUPE_MAP_CLEANUP_SIZE) {
            long window = dedupeWindowSeconds * 1000L;
            lastSentAt.entrySet().removeIf(entry -> now - entry.getValue() >= window);
            suppressedCounts.keySet().retainAll(lastSentAt.keySet());
        }
    }

    // 테스트에서 실제 HTTP 호출 없이 payload 를 확인할 수 있게 분리해 둔다. 2xx 가 아니면 실패로 본다.
    protected int post(String payload) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(webhookUri)
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
        HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() == 429) {
            pausedUntil = now() + retryAfterMillis(response);
        }
        return response.statusCode();
    }

    protected long now() {
        return System.currentTimeMillis();
    }

    private boolean isEnabled() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }

    // 웹훅 호출 중에 JDK HTTP 클라이언트가 남기는 로그가 다시 웹훅으로 가지 않게 거른다.
    private boolean isOwnLog(ILoggingEvent event) {
        String loggerName = event.getLoggerName();
        return loggerName != null && (loggerName.startsWith("jdk.internal.httpclient")
                || loggerName.startsWith("java.net.http")
                || loggerName.equals(DiscordWebhookAppender.class.getName()));
    }

    // 숫자(id, 좌표 등)만 다른 같은 종류의 로그는 하나로 묶는다.
    private String dedupeKey(ILoggingEvent event) {
        IThrowableProxy throwable = event.getThrowableProxy();
        String message = cut(String.valueOf(event.getFormattedMessage()), DEDUPE_KEY_MESSAGE_LIMIT)
                .replaceAll("\\d+", "#");
        return event.getLevel() + "|" + event.getLoggerName() + "|"
                + (throwable == null ? "" : throwable.getClassName()) + "|" + message;
    }

    // 모양: 제목 "🚨 ERROR · dev" / 본문 = 메시지 + 추린 스택트레이스 / 칸 = 요청 · 위치 · 예외 / 아래 = 로거 전체 이름 · 스레드
    private String toPayload(ILoggingEvent event, int suppressed, int dropped) {
        String title = icon(event.getLevel()) + " " + event.getLevel() + " · " + env;
        IThrowableProxy throwable = event.getThrowableProxy();

        StringBuilder description = new StringBuilder();
        if (suppressed > 0) {
            description.append("_같은 로그 ").append(suppressed).append("건 생략_\n");
        }
        if (dropped > 0) {
            description.append("_전송 한도·실패로 직전 ").append(dropped).append("건 누락_\n");
        }
        description.append("**")
                .append(escapeMarkdown(cut(shortenExceptionNames(String.valueOf(event.getFormattedMessage())), MESSAGE_LIMIT)))
                .append("**");

        if (throwable != null) {
            // 코드 블록 여닫는 문자(```)와 줄바꿈 몫을 빼고 남은 길이만큼 스택트레이스를 넣는다
            int remaining = DESCRIPTION_LIMIT - description.length() - 10;
            if (remaining > 100) {
                String stackTrace = compactStackTrace(throwable).replace("```", "'''");
                description.append("\n```\n").append(cut(stackTrace, remaining)).append("\n```");
            }
        }

        List<String> fields = new ArrayList<>();
        String request = event.getMDCPropertyMap().get(RequestLogContextFilter.REQUEST_KEY);
        if (request != null) {
            fields.add(field("요청", "`" + request.replace("`", "'") + "`", false));
        }
        fields.add(field("위치", "`" + simpleName(event.getLoggerName()) + "`", true));
        if (throwable != null) {
            fields.add(field("예외", "`" + simpleName(throwable.getClassName()) + "`", true));
        }

        return "{\"allowed_mentions\":{\"parse\":[]},\"embeds\":[{" // 메시지에 @everyone 이 들어 있어도 알림을 보내지 않는다
                + "\"title\":" + json(cut(title, TITLE_LIMIT)) + ","
                + "\"description\":" + json(cut(description.toString(), DESCRIPTION_LIMIT)) + ","
                + "\"color\":" + color(event.getLevel()) + ","
                + "\"fields\":[" + String.join(",", fields) + "],"
                + "\"footer\":{\"text\":" + json(event.getLoggerName() + " · " + event.getThreadName()) + "},"
                + "\"timestamp\":" + json(Instant.ofEpochMilli(event.getTimeStamp()).toString())
                + "}]}";
    }

    private static String field(String name, String value, boolean inline) {
        return "{\"name\":" + json(name) + ",\"value\":" + json(cut(value, FIELD_VALUE_LIMIT)) + ",\"inline\":" + inline + "}";
    }

    // 예외마다 "클래스: 메시지" 한 줄 + 우리 코드 줄만. 원인(Caused by)은 MAX_CAUSE_DEPTH 단계까지
    private static String compactStackTrace(IThrowableProxy throwable) {
        StringBuilder sb = new StringBuilder();
        IThrowableProxy current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSE_DEPTH; depth++, current = current.getCause()) {
            if (depth > 0) {
                sb.append("Caused by: ");
            }
            sb.append(simpleName(current.getClassName()));
            if (current.getMessage() != null) {
                sb.append(": ").append(shortenExceptionNames(current.getMessage()));
            }
            sb.append('\n');

            StackTraceElementProxy[] frames = current.getStackTraceElementProxyArray();
            if (frames == null) {
                continue;
            }
            // 끝의 commonFrames 줄은 바깥 예외와 같은 줄이라 뺀다
            int ownFrames = Math.max(0, frames.length - current.getCommonFrames());
            List<StackTraceElement> picked = new ArrayList<>();
            for (int i = 0; i < ownFrames && picked.size() < MAX_APP_FRAMES; i++) {
                StackTraceElement frame = frames[i].getStackTraceElement();
                if (frame.getClassName().startsWith(APP_PACKAGE)) {
                    picked.add(frame);
                }
            }
            if (picked.isEmpty()) {
                for (int i = 0; i < Math.min(FALLBACK_FRAMES, ownFrames); i++) {
                    picked.add(frames[i].getStackTraceElement());
                }
            }
            for (StackTraceElement frame : picked) {
                sb.append("  at ").append(simpleName(frame.getClassName())).append('.').append(frame.getMethodName())
                        .append('(').append(frame.getFileName()).append(':').append(frame.getLineNumber()).append(")\n");
            }
            if (ownFrames > picked.size()) {
                sb.append("  … ").append(ownFrames - picked.size()).append("줄 생략\n");
            }
        }
        return sb.toString().stripTrailing();
    }

    private static String shortenExceptionNames(String message) {
        return QUALIFIED_EXCEPTION.matcher(message).replaceAll("$1");
    }

    // COURSE_NOT_FOUND 의 _ 처럼 메시지 안의 글자가 Discord 마크다운(기울임·굵게 등)으로 바뀌지 않게 막는다
    private static String escapeMarkdown(String text) {
        return text.replaceAll("([\\\\*_~`|])", "\\\\$1");
    }

    private static String icon(Level level) {
        if (level == Level.ERROR) {
            return "🚨";
        }
        return level == Level.WARN ? "⚠️" : "ℹ️";
    }

    private long retryAfterMillis(HttpResponse<?> response) {
        long millis = response.headers().firstValue("Retry-After")
                .map(value -> {
                    try {
                        return (long) (Double.parseDouble(value) * 1000);
                    } catch (NumberFormatException e) {
                        return DEFAULT_RETRY_AFTER_MILLIS;
                    }
                })
                .orElse(DEFAULT_RETRY_AFTER_MILLIS);
        return Math.clamp(millis, 1_000, MAX_RETRY_AFTER_MILLIS);
    }

    private static int color(Level level) {
        if (level == Level.ERROR) {
            return COLOR_ERROR;
        }
        return level == Level.WARN ? COLOR_WARN : COLOR_OTHER;
    }

    private static String simpleName(String loggerName) {
        if (loggerName == null) {
            return "";
        }
        int dot = loggerName.lastIndexOf('.');
        return dot < 0 ? loggerName : loggerName.substring(dot + 1);
    }

    private static String cut(String value, int limit) {
        return value.length() <= limit ? value : value.substring(0, limit - 1) + "…";
    }

    private static String json(String value) {
        StringBuilder sb = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }

    public void setEnv(String env) {
        this.env = env;
    }

    public void setDedupeWindowSeconds(int dedupeWindowSeconds) {
        this.dedupeWindowSeconds = dedupeWindowSeconds;
    }

    public void setMaxPerMinute(int maxPerMinute) {
        this.maxPerMinute = maxPerMinute;
    }
}
