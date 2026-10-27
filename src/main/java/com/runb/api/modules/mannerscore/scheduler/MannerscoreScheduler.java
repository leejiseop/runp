package com.runb.api.modules.mannerscore.scheduler;

import com.runb.api.modules.mannerscore.service.MannerscoreBatchService;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매너 점수 지연 반영 스케줄러
 *
 * 투표 익명성을 위해 받은 평가를 바로 반영하지 않는다 (명세: 약 1~3일 뒤 반영)
 * 매일 새벽 4시(한국 시간)에 "어제 0시 이전"에 받은 평가까지 반영하므로,
 * D일에 받은 평가는 D+2일 새벽 4시에 그날 받은 다른 평가와 한꺼번에 반영된다 (약 28 ~ 52시간 뒤)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MannerscoreScheduler {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final MannerscoreBatchService mannerscoreBatchService;

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void applyVotes() {
        OffsetDateTime appliedBefore = LocalDate.now(SEOUL)
                .minusDays(1)
                .atStartOfDay(SEOUL)
                .toOffsetDateTime();

        int updated = mannerscoreBatchService.applyVotes(appliedBefore);
        log.info("매너 점수 반영 완료 appliedBefore={} updatedMembers={}", appliedBefore, updated);
    }
}
