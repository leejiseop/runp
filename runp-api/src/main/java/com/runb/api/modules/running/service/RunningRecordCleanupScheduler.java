package com.runb.api.modules.running.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 종료 요청이 오지 않은 러닝 기록을 10분마다 정리한다.
 * 앱 인스턴스가 하나(compose)라서 여러 서버가 동시에 도는 경우는 고려하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RunningRecordCleanupScheduler {

    private final RunningRecordService runningRecordService;

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT1M")
    public void discardUnfinishedAfterDeadline() {
        int discarded = runningRecordService.discardUnfinishedAfterDeadline();
        if (discarded > 0) {
            log.info("[RunningRecordCleanup] 마감이 지난 미종료 기록 {}건을 정리했습니다.", discarded);
        }
    }
}
