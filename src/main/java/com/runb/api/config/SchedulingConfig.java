package com.runb.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

// @Scheduled 작업 활성화 (RunningRecordCleanupScheduler)
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
