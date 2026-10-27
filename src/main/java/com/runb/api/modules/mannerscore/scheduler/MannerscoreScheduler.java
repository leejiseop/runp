package com.runb.api.modules.mannerscore.scheduler;

import com.runb.api.modules.mannerscore.service.MannerscoreBatchService;
import java.time.OffsetDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매너 점수 지연 반영 스케줄러
 *
 * 투표 익명성을 위해 받은 평가는 바로 반영하지 않는다 (명세: 1~3일 뒤 랜덤 반영)
 * 평가마다 저장할 때 정한 반영 시각(applies_at, 평가 + 랜덤 1~2일)이 있고,
 * 매일 새벽 4시(한국 시간)에 반영 시각이 지난 평가를 점수에 반영한다
 * (반영 시각 뒤 첫 새벽 4시에 반영되므로 실제로는 평가 후 약 1~3일)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MannerscoreScheduler {

    private final MannerscoreBatchService mannerscoreBatchService;

    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void applyVotes() {
        OffsetDateTime now = OffsetDateTime.now();

        int updated = mannerscoreBatchService.applyVotes(now);
        log.info("매너 점수 반영 완료 now={} updatedMembers={}", now, updated);
    }
}
